# 音源插件兼容说明

本项目根据洛雪移动端公开接口独立实现兼容层，未复制洛雪应用源码。

## 当前支持

- UTF-8 .js 文件的 @name / @description / @version / @author / @homepage 头部字段，以及 rawScript。
- globalThis.lx：env=mobile、version=2.0.0、currentScriptInfo、EVENT_NAMES、on、send。
- inited / request / updateAlert 事件；musicUrl 返回 HTTP 地址字符串，也接受包含 url 的对象。
- HTTP 请求的 method、headers、body、form、简单字符串 formData、timeout 及取消函数。
- HTTP 回调的 error、response、body；response 包含 statusCode、headers、body。JSON 对象或数组自动解析。
- buffer.from / bufToString 的 UTF-8、hex、base64；支持 Uint8Array。
- MD5、随机字节、AES-128-CBC（PKCS7）、AES-128-ECB（不填充）、RSA 公钥加密（SPKI / NoPadding）。
- Promise、ES6+ 语法、setTimeout / clearTimeout；能力声明决定可用的平台、音质与操作。

## 限制

当前使用 Android System WebView 的 JavaScript 引擎，行为与洛雪的 QuickJS 并非完全一致。尚未实现洛雪的全部内置对象冻结规则。依赖 Node.js、压缩工具、复杂文件 formData、其他 RSA 密钥格式或桌面端特殊 API 的脚本可能失败。

运行环境禁止网页导航、WebView 自身的网络请求、文件访问、content URI 和 DOM 存储。插件网络请求通过宿主的 HTTP 接口执行；接口不提供收藏、队列、其他脚本或手机文件的读取能力。WebView 的隔离不能保证任意恶意脚本的 CPU / 内存使用受控，只导入可信脚本。

脚本最大 2 MB，HTTP 响应最大 4 MB，并发请求最多 16 个；初始化 20 秒超时、解析 30 秒超时、HTTP 超时最长 60 秒。切换音源会取消旧环境的请求和待返回结果，避免旧结果覆盖新播放操作。

搜索适配支持网易云（wy）、QQ音乐（tx）、酷狗（kg）和酷我（kw）。QQ结果保留 songmid、songId、strMediaMid、albumMid；酷狗结果保留歌曲 ID、主 hash 以及 _types 中各音质 hash；酷我结果将 MUSIC_ 前缀移除并保留数字 RID。音源接收的数据与该歌曲所属平台一致，不会用其他平台 ID 代替。其他平台仍可手动录入完整歌曲信息。

## 故障排查

- 无法导入：确认文件是 UTF-8 JavaScript，头部有 @name，文件大小符合限制。
- 初始化失败：查看音源页面提示，确认提供方接口在线以及脚本适配移动端。
- 平台不支持：换用声明支持该 source 的音源。
- 解析失败：保留报错信息，核对歌曲 ID 与所需字段，或更换音源。
- 播放失败：解析地址可能失效，或媒体格式、访问权限不适合当前设备。

## 验证范围

仓库包含接口测试脚本和安卓模拟器测试，不包含第三方音源。测试覆盖初始化、异步返回、错误、HTTP 回调、二进制编码、AES / MD5、音源切换及存储。真实第三方脚本和真机后台播放仍需要使用者验证。
