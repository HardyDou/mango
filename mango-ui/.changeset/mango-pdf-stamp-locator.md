---
'@mango/file': minor
---

新增 `MangoPdfStampLocator` PDF 签章拖拽定位组件，签章类型、图标、默认尺寸和回显位置均由宿主 props 传入，通过 `confirm` / `cancel` / `update:visible` 回调；补充 `previewContentByToken`、`previewProgress`、`previewArtifact` 预览令牌接口封装，并以独立资源发布 pdf.js worker。
