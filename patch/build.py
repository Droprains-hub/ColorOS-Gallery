"""Apply the photo viewer patch to the existing 16.40.22 modification."""

import argparse
import base64
import hashlib
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile


HERE = Path(__file__).resolve().parent
VISION = Path("com/oplus/aiunit/vision")
PHOTO = Path("com/oplus/gallery/photo_page/ui/PhotoFragment.smali")
BASE_SHA256 = "64afe32144c09b71af42390279aaeea23e65d38f33aa4e6715bbb63ea49284b0"
# The AboutInfo preference opened from 设置 → 关于相册.
GITHUB_URL = "https://github.com/Droprains-hub/ColorOS-Gallery"
GITHUB_PLACEHOLDER = '"https://github.com/"'


def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Expected one patch site for {old!r}")
    return text.replace(old, new, 1)


def edit(path, old, new):
    path.write_text(replace_once(path.read_text(encoding="utf-8"), old, new), encoding="utf-8")


def patch_photo(smali):
    decoration = smali / VISION / "emx.smali"
    edit(decoration, '    :cond_f1\n    new-instance v1, Lcom/oplus/aiunit/vision/hlx;',
         '    :cond_f1\n'
         '    iget-object v1, v0, Lcom/oplus/aiunit/vision/rex$b;->b:Ljava/util/ArrayList;\n'
         '    invoke-direct {p0, v1, v6}, Lcom/oplus/aiunit/vision/emx;->modAppendOverflow(Ljava/util/ArrayList;Ljava/util/ArrayList;)V\n'
         '    new-instance v1, Lcom/oplus/aiunit/vision/hlx;')
    with decoration.open("a", encoding="utf-8") as smali_file:
        smali_file.write("\n" + (HERE / "photo_menu.smali.inc").read_text(encoding="utf-8"))

    edit(smali / VISION / "hlx.smali", '    :cond_53\n    invoke-static {p1}, Ljava/lang/Integer;',
         '    :cond_53\n'
         '    invoke-virtual {p2, p1}, Lcom/oplus/aiunit/vision/emx;->modSelect(I)Z\n'
         '    move-result v0\n'
         '    if-nez v0, :goto_5c\n'
         '    invoke-static {p1}, Ljava/lang/Integer;')
    edit(smali / VISION / "cmx.smali", '    sget-object p0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;',
         '    invoke-static {p1}, Lcom/oplus/gallery/mod/PhotoTools;->register(Landroid/view/Menu;)V\n'
         '    sget-object p0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;')

    result = '    invoke-super {p0, p1, p2, p3}, Landroidx/fragment/app/Fragment;->onActivityResult(IILandroid/content/Intent;)V\n'
    edit(smali / PHOTO, result, result +
         '    invoke-static {p0, p1, p2}, Lcom/oplus/gallery/mod/PhotoTools;->onActivityResult(Landroidx/fragment/app/Fragment;II)Z\n'
         '    move-result v0\n'
         '    if-eqz v0, :photo_original_result\n'
         '    return-void\n'
         '    :photo_original_result\n')
    with (smali / PHOTO).open("a", encoding="utf-8") as smali_file:
        smali_file.write("\n" + (HERE / "photo_details.smali.inc").read_text(encoding="utf-8"))


def patch_author(smali):
    path = smali / "com/oplus/gallery/mod/AboutInfo.smali"
    source = path.read_text(encoding="utf-8")
    source = replace_once(source, '"\\u4f5c\\u8005"', '"\\u4f5c\\u8005\\uff1a\\u4e91\\u7199\\u9047\\u693f"')
    source, count = re.subn(r'    \.line 29\n.*?(?=    \.line 30\n)', "", source, count=1, flags=re.S)
    if count != 1 or r'"\u4e91\u7199\u9047\u6a18"' in source:
        raise ValueError("Author summary patch site did not match")
    # Field initial value, the GitHub row summary and the click handler all use the same placeholder.
    if source.count(GITHUB_PLACEHOLDER) != 3:
        raise ValueError("Expected three placeholder github url sites")
    source = source.replace(GITHUB_PLACEHOLDER, f'"{GITHUB_URL}"')
    path.write_text(source, encoding="utf-8")


def compile_photo(work, build_tools, android_jar):
    # Fragment is already bundled in the APK. Only these declarations are needed to compile the helper.
    stub = work / "stub/androidx/fragment/app/Fragment.java"
    stub.parent.mkdir(parents=True, exist_ok=True)
    stub.write_text("""package androidx.fragment.app;
public abstract class Fragment {
    public abstract android.content.Context getContext();
    public abstract void startIntentSenderForResult(android.content.IntentSender sender, int request,
        android.content.Intent fill, int mask, int values, int extra, android.os.Bundle options)
        throws android.content.IntentSender.SendIntentException;
}
""", encoding="utf-8")
    photo_stub = work / "stub/com/oplus/gallery/photo_page/ui/PhotoFragment.java"
    photo_stub.parent.mkdir(parents=True, exist_ok=True)
    photo_stub.write_text("""package com.oplus.gallery.photo_page.ui;
public abstract class PhotoFragment extends androidx.fragment.app.Fragment {
    public abstract void modRefreshExif(android.net.Uri uri);
}
""", encoding="utf-8")
    classes = work / "javac"
    classes.mkdir(exist_ok=True)
    dependencies = [android_jar, work / "exifinterface.jar", work / "heifwriter.jar"]
    run("javac", "--release", 17, "-encoding", "UTF-8", "-classpath", os.pathsep.join(map(str, dependencies)),
        "-d", classes, stub, photo_stub, *sorted((HERE / "src").rglob("*.java")))
    photo = work / "photo"
    photo.mkdir(exist_ok=True)
    run("java", "-cp", build_tools / "lib/d8.jar", "com.android.tools.r8.D8", "--release", "--min-api", 33,
        "--lib", android_jar, "--output", photo, *sorted((classes / "com/oplus/gallery/mod").glob("*.class")))
    return photo / "classes.dex"


def pack(base, work, photo):
    unsigned = work / "unsigned.apk"
    changed = {name: work / ("patched-" + name) for name in ("classes2.dex", "classes19.dex")}
    with zipfile.ZipFile(base, "r") as source, zipfile.ZipFile(unsigned, "w") as target:
        for entry in source.infolist():
            upper = entry.filename.upper()
            if upper.startswith("META-INF/") and upper.count("/") == 1 and (
                    upper == "META-INF/MANIFEST.MF" or upper.endswith((".SF", ".RSA", ".DSA", ".EC"))):
                continue
            # zipalign regenerates local alignment. Avoid copying stale padding from the source.
            info = zipfile.ZipInfo(entry.filename, entry.date_time)
            info.compress_type = entry.compress_type
            info.external_attr = entry.external_attr
            data = changed[entry.filename].read_bytes() if entry.filename in changed else source.read(entry)
            target.writestr(info, data)
        if "classes20.dex" in source.namelist():
            raise ValueError("classes20.dex already exists")
        target.write(photo, "classes20.dex", compress_type=zipfile.ZIP_DEFLATED)
    return unsigned


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--work", type=Path, required=True,
                        help="contains smali.jar, baksmali.jar, exifinterface.jar and heifwriter.jar")
    parser.add_argument("--sdk", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--signing-bundle", type=Path, required=True, help="existing mod signing key bundle")
    args = parser.parse_args()
    with args.apk.open("rb") as base:
        if hashlib.file_digest(base, "sha256").hexdigest() != BASE_SHA256:
            raise ValueError("Input must be the existing 16.40.22 mod with the documented SHA-256")
    work = args.work
    tools = args.sdk / "build-tools/36.0.0"
    with zipfile.ZipFile(args.apk) as archive:
        for number, patch in [(2, patch_photo), (19, patch_author)]:
            name = f"classes{number}.dex"
            archive.extract(name, work)
            folder = work / f"build-smali{number}"
            run("java", "-jar", work / "baksmali.jar", "disassemble", "--jobs", 8, "--output", folder, work / name)
            patch(folder)
            run("java", "-jar", work / "smali.jar", "assemble", "--api", 30, "--jobs", 8, "--output",
                work / ("patched-" + name), folder)
    unsigned = pack(args.apk, work, compile_photo(work, tools, args.sdk / "platforms/android-36/android.jar"))
    aligned = work / "aligned.apk"
    run(tools / "zipalign.exe", "-f", "-P", 16, 4, unsigned, aligned)

    bundle = args.signing_bundle.read_bytes()
    begin = bundle.index(b"-----BEGIN CERTIFICATE-----")
    end = bundle.index(b"-----END CERTIFICATE-----") + len(b"-----END CERTIFICATE-----")
    cert = bundle[begin:end]
    fingerprint = hashlib.sha256(base64.b64decode(b"".join(cert.splitlines()[1:-1]))).hexdigest()
    if fingerprint != "c0830dd975886ee25a53cac50672a83498f8b38428fc8ded9641a79b646a107b":
        raise ValueError("Signing certificate must match the existing mod")
    key_size = int.from_bytes(bundle[end:end + 4], "big")
    with tempfile.TemporaryDirectory(dir=work) as signing:
        signing = Path(signing)
        (signing / "cert.pem").write_bytes(cert + b"\n")
        (signing / "key.pk8").write_bytes(bundle[end + 4:end + 4 + key_size])
        run("java", "-jar", tools / "lib/apksigner.jar", "sign", "--cert", signing / "cert.pem",
            "--key", signing / "key.pk8", "--v4-signing-enabled", "false", "--out", args.output, aligned)
    run("java", "-jar", tools / "lib/apksigner.jar", "verify", "--print-certs", args.output)
    run(tools / "zipalign.exe", "-c", "-P", 16, 4, args.output)


if __name__ == "__main__":
    main()
