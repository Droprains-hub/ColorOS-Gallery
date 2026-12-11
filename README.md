# ColorOS 相册 16.40.22 Mod

> ColorOS 相册（相册 16.40.22）修改版：补全相册支持格式、自定义相册显示格式、便携图片格式转换、图片元数据修改。

| 项目 | 说明 |
| --- | --- |
| 包名 | `com.coloros.gallery3d` |
| 版本 | 16.40.22（versionCode `16040022`） |
| 最低系统 | Android 13（SDK 33），targetSdk 36 |
| 已测试 | ColorOS 13、ColorOS 16 |
| 安装包 | 见 [Releases](https://github.com/Droprains-hub/ColorOS-Gallery/releases)（本仓库不含 APK） |
| 签名 | 修改版自签证书 `c0830dd9…107b`，与官方不同 |

> **本仓库不包含 APK 本体。** 修改版 APK 约 209 MB，超过 GitHub 单文件 100 MB 限制，请作为 **Release 资产** 上传（见 `release/README.md`），不要直接提交进仓库。

<!--
界面预览：把截图放到 docs/images/ 后启用下面的图片
![格式转换](docs/images/convert.png)
![元数据编辑](docs/images/exif.png)
-->

## 功能特性

### 1. 补全相册支持格式

官方查询只认 `media_type=1/3` 且要求宽高有效，很多扩展名的图片会被当成“未知文件”而不显示。修改后把扩展名与 `image/*` MIME 一并纳入查询条件，补上这些格式：

`jfif` `jpe` `jif` `jfi` `jp2` `j2k` `jxl` `ico` `svg` `tif` `tiff` `bmp` `dng` `cr2` `nef` `arw` `orf` `raf` `rw2` `pef` `srw`

原有的 `jpg` `jpeg` `png` `webp` `gif` `avif` `heic` `heif` 继续可用。

> 能不能出现在列表、能不能出缩略图、能不能打开，取决于机型的系统扫描器与解码器：某扩展名如果被系统归为未知文件、且没有写入有效宽高，仍然不会显示；JXL / JP2 / RAW 等即使入库，系统没有解码器时也无法预览内容。

### 2. 自定义相册显示格式

**设置 → 更多功能 → 显示的照片格式**，多选 15 个常用扩展名：

```text
jpg jpeg jpe jfif png webp bmp tif tiff avif heic heif dng jxl gif
```

- 默认全部勾选（不做扩展名过滤），所有能识别到的图片都会显示；
- 取消勾选的格式不会出现在照片 / 图集列表；
- 全部取消则不显示任何图片。

### 3. 便携图片格式转换

照片查看页 **⋮ → 格式转换**：

- 目标格式：PNG / JPG / JPEG / WEBP / HEIC / AVIF，列表按设备实际可用的编解码器筛选；
- 保存方式二选一：**替换当前图片**（写回原 URI 并更新名称、MIME、扩展名）或 **另存为新图片**（保存到 `Pictures/FormatConvert/` 并通知相册扫描）；
- 转换保留可保留的 EXIF，仅支持静态图片；
- 替换前预检同名目标与原文件内容，失败会用备份回滚。

### 4. 图片元数据修改

照片查看页 **⋮ → 元数据编辑**，八项字段：

| 字段 | EXIF 标签 |
| --- | --- |
| 纬度 | `GPSLatitude` |
| 经度 | `GPSLongitude` |
| 地点 | `GPSAreaInformation` |
| 拍摄时间 | `DateTimeOriginal` |
| ISO | `PhotographicSensitivity` |
| 厂商 | `Make` |
| 型号 | `Model` |
| 镜头 | `LensModel` |

- 每行可「编辑」与「恢复」本次打开时的值，统一「保存」后回读校验，并刷新原生详情页；
- 可写格式：**JPG / JPEG、PNG、WEBP**；HEIC、AVIF 等只读格式会说明原因，不会假装保存成功。

### 5. 关于相册

**设置 → 关于相册**：作者「云熙遇椿」、GitHub 仓库链接。

## 温馨提示

1. **免 root 需要用 ADB 卸载原版后才能安装**，否则会因签名不同而失败。
2. **无法从相册内跳转私密保险箱**，需要手动打开「私密保险箱」查看。
3. 仅在 **ColorOS 13 / ColorOS 16** 上测试过，其他系统版本不保证可用。

## 安装

### 免 root（ADB）

```bash
# 1. 卸载已安装的官方相册（系统镜像仍保留，可随时恢复）
adb shell pm uninstall --user 0 com.coloros.gallery3d

# 2. 安装修改版
adb install -r 相册_16.40.22_格式转换与元数据.apk
```

如果提示签名冲突，先彻底卸载再装：

```bash
adb shell pm uninstall com.coloros.gallery3d
adb install 相册_16.40.22_格式转换与元数据.apk
```

想回到官方版：

```bash
adb shell cmd package install-existing com.coloros.gallery3d
```

### 覆盖安装

新包沿用旧修改版的签名，可直接覆盖安装同签名的旧修改版；官方相册使用另一张证书，**不能**覆盖安装官方 16.40.22。

> 重装会清空相册自身的设置数据，首次打开需重新同意隐私协议；照片文件不受影响。

## 已知限制

- **私密图集 / 清理迁移会闪退**  
  重签名后应用变成普通用户应用，丢失官方系统特权权限（`com.oplus.permission.safe.SECURITY`、私密空间相关权限），点击入口会在 `startActivity` 处抛 `SecurityException`。代码层只能隐藏入口，不能恢复功能；要恢复必须做成系统应用（root 替换 `/product/priv-app/OppoGallery2`）。

- **隐藏入口未完成**  
  私密图集 / 清理建议行由 RecyclerView / Preference 重新绑定，View 层 `GONE` 会被覆盖，需要改 adapter 数据源，当前版本未包含。

- **私密保险箱不可跳转**  
  相册内不再提供跳转私密保险箱的入口，需要手动打开。

## 校验

```text
相册_16.40.22_格式转换与元数据.apk（修改版）
SHA-256: 824CCE81408DA4F7BF2C19AA767537A4D38F679F083A267AF6B3401529F0C6A0
大小: 209,324,924
签名证书 SHA-256: c0830dd975886ee25a53cac50672a83498f8b38428fc8ded9641a79b646a107b

相册_16.40.22_mod.apk（上一版修改版，构建输入）
SHA-256: 64AFE32144C09B71AF42390279AAEEA23E65D38F33AA4E6715BBB63EA49284B0
大小: 209,328,971

相册_16.40.22.apk（官方原包）
SHA-256: 4955BA42F99ED4B20E9CA0BBCC95FEDB949DA75F474FB395153192D8527C4A17
大小: 205,208,277
```

## 修改点

只替换 / 新增 dex，不改资源、不改 Manifest：

| dex | 修改内容 |
| --- | --- |
| `classes.dex` | `MainTabAlbumSetFragment.E1` 注入隐藏入口尝试（当前版本未生效，可移除） |
| `classes2.dex` | `com.oplus.aiunit.vision.jp60.b(int,int)` 查询条件加入扩展名 / `image/*`，保留宽高有效性检查；照片查看页 `PhotoTopMenuDecoration` 菜单与详情刷新 |
| `classes3.dex` | `SettingsActivity$SettingFragment.onCreatePreferences` 注入“显示的照片格式”和“作者 / GitHub”设置项 |
| `classes18.dex` | `FormatFilter`：设置读写、勾选项、查询条件生成 |
| `classes19.dex` | `AboutInfo`：作者 / GitHub 行 |
| `classes20.dex` | 格式转换与 EXIF 编辑实现（新增，见 `patch/`） |

## 目录结构

```text
README.md
CHANGELOG.md
CHECKSUMS.txt
docs/
  实现说明.md                    # 实现细节、SQL、签名与限制
  提示词_格式支持与转换元数据.md    # 需求提示词（历史记录）
release/
  README.md                      # APK 发布流程与仓库信息建议
  RELEASE_NOTES.md               # 可直接粘贴到 Release 的说明
patch/                           # 新增功能源码与 APK 构建脚本
```

## 从源码构建

`patch/build.py` 在上一版修改版（`相册_16.40.22_mod.apk`）的基础上重建 `classes2.dex`、`classes19.dex` 并加入 `classes20.dex`：

```bash
python patch/build.py 相册_16.40.22_mod.apk \
  --work <含 smali.jar / baksmali.jar / exifinterface.jar / heifwriter.jar 的目录> \
  --sdk <Android SDK> \
  --output out.apk \
  --signing-bundle <签名 bundle>
```

依赖 JDK 21、Python 3.11+、Android SDK 36 / Build Tools 36.0.0，细节见 `docs/实现说明.md`。

## 免责声明

仅供个人设备上的学习与备份用途，与 OPPO / ColorOS 官方无关。修改系统相册可能导致数据丢失、功能异常或无法接收官方更新，使用前请自行备份并自行承担风险。请勿用于商业分发。
