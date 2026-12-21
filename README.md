# XYU Music

面向个人使用的开源安卓音乐播放器，可导入洛雪音乐移动端格式的音源脚本。Android 8.0 及以上，当前版本 0.2.0。

## 首版功能

- 搜索网易云、QQ音乐、酷狗和酷我歌曲，支持平台切换、分页、取消请求和搜索历史。
- 页面提示当前音源是否支持所选平台；搜索结果保留 MID、RID 和不同音质的 hash，供音源解析播放地址。
- 从文件或 HTTP / HTTPS 网址导入 .js 音源；支持启用、停用、删除及首选音质。
- 使用 Media3 播放，支持后台播放、媒体通知、播放暂停、上一首、下一首和进度拖动。
- 播放队列和本地收藏持久保存。
- 支持 LRC 歌词同步；优先向声明 lyric 能力的音源请求歌词，网易云歌曲可回退到歌词服务。
- 其他平台可录入 source、songmid、name 等歌曲 JSON 信息后加入队列。

应用不会附带第三方音源脚本或音乐资源。搜索接口可能因平台变化而不可用，应用会显示具体错误并允许重试。播放是否成功取决于音源支持的平台、接口状态和返回地址的可用性。独立歌单、封面展示和下载尚未实现；未承诺兼容所有洛雪脚本。

## 使用

1. 在 Actions 的 Android build 运行页下载 xyu-music-debug-apk 构建产物，解压后安装 app-debug.apk。
2. 打开「音源」，从可信的提供方获取 .js 脚本并导入，等待显示「音源已就绪」。
3. 在「搜索」选择平台并搜索歌曲，点击播放；可收藏歌曲或加入播放队列。结果底部可加载下一页。
4. 点击底部歌曲区域展开进度与歌词，右上角可管理播放队列。

Debug APK 使用测试签名。不同云端构建的测试签名可能变化；无法覆盖安装时，请先导出需要保留的数据或保留原安装，不要直接卸载以免丢失收藏。当前尚未提供数据导出，长期使用前需要稳定签名版本。

## 云端验证

推送到 main、Pull Request 或手动触发都会运行 Java 单元测试、Android Lint、脚本桥接测试并构建 APK。随后在 Android 29 模拟器运行脚本接口、歌曲字段、分页与取消、存储及实际播放测试。APK 与测试报告上传到 Actions 的 Artifacts。自动测试使用固定歌曲数据与本地 HTTP 服务，不依赖外部音乐平台的在线状态。

## 本地构建

需要 JDK 17、Android SDK 36 和 Gradle 8.13：

```sh
gradle testDebugUnitTest lintDebug assembleDebug
node --test tests/runtime.test.cjs
```

## 项目结构

界面由 MainActivity 管理；PlaybackService 负责播放队列和媒体会话；SourceRuntime 为导入的脚本建立独立的受限 WebView；HttpTools 和 CryptoBridge 提供脚本允许使用的网络与工具接口。Library 保存个人数据；SearchRepository 提供搜索与歌词。

脚本兼容范围、限制与排查方式见 [插件兼容说明](docs/plugin-compatibility.md)。贡献时请保持音源脚本与搜索适配器分离，避免将第三方脚本或凭据提交到仓库。

## 许可证

Apache-2.0，详见 LICENSE；依赖声明见 THIRD_PARTY_NOTICES.md。
