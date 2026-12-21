# 多平台搜索

0.2.0 提供网易云、QQ音乐、酷狗和酷我独立搜索。歌曲播放地址仍由导入的音源提供。切换平台后保留关键词并重新搜索；音源未支持所选平台时，页面提示需更换音源。

每页向服务请求 30 条主记录。酷狗可能包含歌曲版本分组，因此显示数量可以超过 30；应用使用歌曲 ID 和 hash 区分版本。分页追加会合并重复结果。下一页失败时保留已加载的歌曲，可以重试。取消请求、修改搜索关键词或切换平台会取消旧请求，迟到的结果不会覆盖新搜索。

搜索历史保存在本机，最多 12 条，重复关键词移到最前。点击历史可以搜索，支持清空。最后选择的平台也保存在本机。

| 平台 | 搜索入口 | 传给音源的关键字段 |
| --- | --- | --- |
| 网易云 | music.163.com/api/search/get/web | songmid（数字歌曲 ID）、albumId |
| QQ音乐 | u.y.qq.com/cgi-bin/musicu.fcg | songmid（MID）、songId、strMediaMid、albumMid |
| 酷狗 | mobileservice.kugou.com/api/v3/search/song | songmid、hash、_types[quality].hash |
| 酷我 | search.kuwo.cn/r.s | songmid（去除 MUSIC_ 前缀的 RID）、音质信息 |

这些搜索服务由音乐平台维护，没有稳定性保证。网络错误、HTTP 错误、服务错误和响应格式变化会显示失败提示；正常空结果显示「没有找到歌曲」。音源不支持某个平台不会影响该平台搜索。
