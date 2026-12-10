package com.panwear.watch.shizuku;

/**
 * 运行在 Shizuku user service（shell/root 身份）里的文件访问接口。
 * Wear OS 没有「所有文件访问」设置项，应用进程本身无法浏览公共存储，
 * 因此把列目录/复制文件放到有 shell 权限的独立进程执行。
 */
interface IFileService {
    /** 列出目录，返回 JSON 数组字符串：[{"name","path","isDir","size","canRead"}, ...] */
    String listDir(String path);

    /** 把源文件复制到 app 可读取的目标路径（src 为 shell 可读路径），返回是否成功 */
    boolean copyToAppReadable(String src, String dest);

    /** 读取文本文件内容（预览用），返回内容或空串 */
    String readText(String path, int maxBytes);

    /** 删除文件（FileManager 中删除外部文件用），返回是否成功 */
    boolean deleteFile(String path);

    /** 获取 Shizuku 进程 UID（0=root, 2000=shell），用于诊断 */
    int uid();
}
