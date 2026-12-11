# ColorOS 相册 16.40.22 Mod

> ColorOS 相册（相册 16.40.22）修改版：补全相册支持格式、自定义相册显示格式、便携图片格式转换、图片元数据修改。

| 项目 | 说明 |
| --- | --- |
| 包名 | `com.coloros.gallery3d` |
| 版本 | 16.40.22（versionCode `16040022`） |
| 最低系统 | Android 13（SDK 33），targetSdk 36 |
| 已测试 | ColorOS 13、ColorOS 16 |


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


## 温馨提示

1. **免 root 需要用 ADB 卸载原版后才能安装**，否则会因签名不同而失败。
2. **无法从相册内跳转私密保险箱**，需要手动打开「私密保险箱」查看。
3. 仅在 **ColorOS 13 / ColorOS 16** 上测试过，其他系统版本不保证可用。

## 安装

### 免 root（ADB）

```bash
# 1. 卸载已安装的官方相册（系统镜像仍保留，可随时恢复）
adb shell pm uninstall --user 0 com.coloros.gallery3d

l -r 相册_16.40.22_格式转换与元数据.apk
```

如果提示签名冲突，先彻底卸载：

```bash
adb shell pm uninstall com.coloros.gallery3d
```

想回到官方版：

```bash
adb shell cmd package install-existing com.coloros.gallery3d
```



> 重装会清空相册自身的设置数据，首次打开需重新同意隐私协议；照片文件不受影响。

## 已知限制

- **私密图集 / 清理迁移会闪退**  
  重签名后应用变成普通用户应用，丢失官方系统特权权限（`com.oplus.permission.safe.SECURITY`、私密空间相关权限），点击入口会在 `startActivity` 处抛 `SecurityException`。代码层只能隐藏入口，不能恢复功能；要恢复必须做成系统应用（root 替换 `/product/priv-app/OppoGallery2`）。

- **隐藏入口未完成**  
  私密图集 / 清理建议行由 RecyclerView / Preference 重新绑定，View 层 `GONE` 会被覆盖，需要改 adapter 数据源，当前版本未包含。

- **私密保险箱不可跳转**  
  相册内不再提供跳转私密保险箱的入口，需要手动打开。


## 免责声明

仅供个人设备上的学习与备份用途，与 OPPO / ColorOS 官方无关。修改系统相册可能导致数据丢失、功能异常或无法接收官方更新，使用前请自行备份并自行承担风险。请勿用于商业分发。
