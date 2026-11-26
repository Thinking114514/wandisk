# 功能 → HTTP 接口 → 关键参数 → 返回字段对照表

「验证方法」统一说明：
1. 用 Chrome 登录 pan.baidu.com，F12 → Network，执行对应操作，看 XHR；
2. 复制为 cURL（Copy as cURL），可离线核对参数名与返回字段；
3. openapi 接口以 [官方文档](https://pan.baidu.com/union/doc/) 为准。

| 功能 | HTTP 接口 | 关键参数 | 返回字段（已确认 / 待确认） |
|---|---|---|---|
| 列表 | `GET https://pan.baidu.com/api/list` | `dir,start,limit,order,channel=chunlei,web=1,app_id=250528,clienttype=0`，Cookie:BDUSS，UA/Referer 网页通道 | `errno,list[].fs_id/server_filename/path/isdir/size/server_mtime/category/md5/thumbs,has_more`（网页通道字段，`has_more` 以抓包复核） |
| 搜索 | `GET https://pan.baidu.com/api/search` | `key,page,num,recursion=1` + 网页公共参数 | 同 list 的 `errno,list[]` |
| 容量 | `GET https://pan.baidu.com/api/quota` | `checkfree=1,checkexpire=1` | `errno,total,used,free,expire`（官方 openapi 同字段） |
| 会员/身份 | `GET https://pan.baidu.com/api/membership/user` | `web=1,clienttype=0` | `level,is_vip,expire_time`（**TODO: verify**，非官方文档） |
| 模板变量 | `GET https://pan.baidu.com/api/gettemplatevariable` | `fields=["bdstoken","sign","timestamp","uk"]` | `errno,result.{bdstoken,sign,timestamp,uk}` |
| 下载直链 | `GET https://pan.baidu.com/api/download` | `sign,timestamp,fidlist=[fs_id],type=dlink` | `errno,dlink` |
| 新建文件夹 | `GET https://pan.baidu.com/api/create` | `a=commit,path,isdir=1,block_list=[]` | `errno` |
| 重命名/删除/移动/复制 | `GET https://pan.baidu.com/api/filemanager` | `opera=rename|delete|move|copy,filelist=[paths],newname/dest` | `errno` |
| 回收站列表 | `GET https://pan.baidu.com/api/recycle/list` | `page,num` | `errno,list[]` |
| 恢复/彻底删除 | `GET https://pan.baidu.com/api/recycle/restore` / `.../recycle/delete` | `fidlist=[paths]` | `errno` |
| 创建分享 | `GET https://pan.baidu.com/api/share/set` | `fid_list=[paths],period,pwd,schannel=4` | `errno,link,shorturl,shareid`（网页版；openapi 为 `POST /apaas/1.0/share/set`，付费接口） |
| 取消分享 | `GET https://pan.baidu.com/api/share/cancel` | `shareid_list=[id]` | `errno` |
| 设备码 | `GET https://openapi.baidu.com/oauth/2.0/device/code` | `response_type=device_code,client_id,scope=basic,netdisk,openapi=xpansdk` | `device_code,user_code,verification_url,qrcode_url,expires_in,interval`（官方文档） |
| 换 token | `GET https://openapi.baidu.com/oauth/2.0/token` | `grant_type=device_token,code,client_id,client_secret` | `access_token,refresh_token,expires_in,scope`（官方文档） |
| 刷新 token | `GET https://openapi.baidu.com/oauth/2.0/token` | `grant_type=refresh_token,refresh_token,client_id,client_secret` | 同上 |
| 预上传 | `GET https://pan.baidu.com/api/precreate` | `path,size,isdir=0,block_list=[md5s],autoinit=1,rtype=3` | `errno,uploadid,return_type,block_list`（网页版） |
| 分片上传 | `POST https://d.pcs.baidu.com/rest/2.0/pcs/superfile2` | multipart：`method=upload,type=tmpfile,path,uploadid,partseq,file` | 每片返回 md5（**TODO: verify** 域名） |
| 上传合并 | `GET https://pan.baidu.com/api/create` | `a=commit,path,size,uploadid,block_list,isdir=0,rtype=3` | `errno` |
| 缩略图 | list 返回 `thumbs.url1/url2` | Coil 直接加载（不渲染原图） | 见 list |

## 错误码映射
见 `BaiduErrorMapper.kt`：`-6` 未登录、`-9` 文件不存在、`2` 参数错误、`-62` 验证码、`31045/31066` 风控。
