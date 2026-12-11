# 更新日志

## v16.40.22-mod-3 · 2026-12-11

- 修复：设置 → 关于相册 里的 GitHub 链接改为 [Droprains-hub/ColorOS-Gallery](https://github.com/Droprains-hub/ColorOS-Gallery)（此前为占位地址）。
- 文档：README 补全功能说明、支持格式、安装步骤与温馨提示；新增本更新日志与 Release 说明模板。
- 重新打包并签名，安装包 SHA-256 `824CCE81…0C6A0`，可直接覆盖安装 mod-2。

## v16.40.22-mod-2 · 2026-12-11

- 新增：照片查看页 ⋮ 菜单「格式转换」，支持 PNG / JPG / JPEG / WEBP / HEIC / AVIF，可替换原图或另存到 `Pictures/FormatConvert/`。
- 新增：照片查看页 ⋮ 菜单「元数据编辑」，可编辑纬度、经度、地点、拍摄时间、ISO、厂商、型号、镜头八项 EXIF 字段。
- 修复：`media_type=0` 的空白图片条目（要求 `width>0 AND height>0` 才显示）。
- 新增：`patch/` 构建脚本与功能源码入仓。

## v16.40.22-mod-1

- 新增：设置 → 更多功能 →「显示的照片格式」，多选 15 个常用扩展名，未勾选格式不再显示。
- 新增：设置 → 关于相册 内的「作者 / GitHub」两行。
- 修改：MediaStore 查询条件补入图片扩展名与 `image/*` MIME，补全相册支持格式。
