package com.mobimeta.remeta

import com.mobimeta.core.BookDocument

class AndroidStrings(private val language: () -> UiLanguage) {
    operator fun get(key: String): String =
        if (language() == UiLanguage.CHINESE) zh[key] ?: en.getValue(key) else en.getValue(key)

    fun localizeMessage(message: String): String =
        if (language() == UiLanguage.CHINESE) messageZh[message] ?: message else message

    fun keysMatch(): Boolean = en.keys == zh.keys

    private val en = mapOf(
        "appName" to "ReMeta",
        "open" to "Open book",
        "openRecent" to "Recent books",
        "save" to "Save copy",
        "saved" to "File saved",
        "closeBook" to "Close book",
        "fullName" to "Full Name",
        "headerInfo" to "Header Info",
        "records" to "EXTH Records",
        "recordType" to "Record Type",
        "value" to "Value",
        "add" to "Add",
        "remove" to "Delete",
        "removeRecent" to "Remove",
        "clearRecent" to "Clear recent books",
        "details" to "Details",
        "settings" to "Settings",
        "language" to "Language",
        "theme" to "Theme",
        "textSize" to "Text size",
        "buttonColor" to "Theme color",
        "accentColor" to "Accent color",
        "appearance" to "Appearance",
        "followSystem" to "Follow system",
        "light" to "Light",
        "dark" to "Dark",
        "textSizeTitle" to "Text size",
        "themeColorTitle" to "Theme color",
        "accentColorTitle" to "Accent color",
        "hue" to "Hue",
        "saturation" to "Saturation",
        "brightness" to "Brightness",
        "reset" to "Reset",
        "safeMode" to "Safe mode",
        "error" to "Error",
        "ok" to "OK",
        "cancel" to "Cancel",
        "close" to "Close",
        "discard" to "Discard",
        "unsavedTitle" to "Unsaved changes",
        "unsavedBody" to "Save a copy before leaving this book?",
        "riskTitle" to "Risky metadata save",
        "riskBody" to "This file is hybrid or DRM-protected. ReMeta updates metadata only and keeps the output only after strict validation.",
        "continueSave" to "Continue",
        "rawBytes" to "Raw bytes",
        "page" to "Page",
        "previous" to "Previous",
        "next" to "Next",
        "type" to "Type",
        "loading" to "Opening book...",
    )

    private val zh = mapOf(
        "appName" to "ReMeta",
        "open" to "打开书籍",
        "openRecent" to "最近书籍",
        "save" to "保存副本",
        "saved" to "文件已保存",
        "closeBook" to "关闭书籍",
        "fullName" to "完整书名",
        "headerInfo" to "头部信息",
        "records" to "EXTH 记录",
        "recordType" to "记录类型",
        "value" to "值",
        "add" to "新增",
        "remove" to "删除",
        "removeRecent" to "移除",
        "clearRecent" to "清空最近书籍",
        "details" to "详情",
        "settings" to "设置",
        "language" to "语言",
        "theme" to "主题",
        "textSize" to "文本大小",
        "buttonColor" to "主题色",
        "accentColor" to "重点色",
        "appearance" to "外观",
        "followSystem" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
        "textSizeTitle" to "文本大小",
        "themeColorTitle" to "主题色",
        "accentColorTitle" to "重点色",
        "hue" to "色相",
        "saturation" to "饱和度",
        "brightness" to "亮度",
        "reset" to "重置",
        "safeMode" to "安全模式",
        "error" to "错误",
        "ok" to "确定",
        "cancel" to "取消",
        "close" to "关闭",
        "discard" to "放弃修改",
        "unsavedTitle" to "存在未保存的修改",
        "unsavedBody" to "离开此书籍前是否保存副本？",
        "riskTitle" to "高风险元数据保存",
        "riskBody" to "此文件为混合格式或受 DRM 保护。ReMeta 仅更新元数据，且只有严格验证通过后才保留输出文件。",
        "continueSave" to "继续",
        "rawBytes" to "原始字节",
        "page" to "页",
        "previous" to "上一页",
        "next" to "下一页",
        "type" to "类型",
        "loading" to "正在打开书籍...",
    )

    private val messageZh = mapOf(
        "File does not exist" to "文件不存在",
        "Only .mobi, .azw, and .azw3 files are supported" to "仅支持 .mobi、.azw 和 .azw3 文件",
        "Invalid metadata values" to "元数据值无效",
        "Target folder is invalid" to "目标位置无效",
        "Content records changed during save validation" to "保存验证发现正文记录发生变化",
    )
}

fun BookDocument.formatHeaderInfo(): String {
    val h = headerInfo
    return buildString {
        appendLine("PDB Header")
        appendLine("----------")
        appendLine("Name: ${h.pdbName}")
        appendLine("Version: ${h.pdbVersion}")
        appendLine("Creation Date: ${h.creationDate}")
        appendLine("Modification Date: ${h.modificationDate}")
        appendLine("Record Count: ${h.recordCount}")
        appendLine()
        appendLine("PalmDOC Header")
        appendLine("--------------")
        appendLine("Compression: ${h.compression}")
        appendLine("Text Length: ${h.textLength}")
        appendLine("Text Record Count: ${h.textRecordCount}")
        appendLine("Encryption Type: ${h.encryptionType}")
        appendLine()
        appendLine("MOBI Header")
        appendLine("-----------")
        appendLine("Header Length: ${h.mobiHeaderLength}")
        appendLine("Mobi Type: ${h.mobiType}")
        appendLine("Unique ID: ${h.uniqueId}")
        appendLine("File Version: ${h.fileVersion}")
        appendLine("Full Name Offset: ${h.fullNameOffset}")
        appendLine("Full Name Length: ${h.fullNameLength}")
        appendLine("EXTH Flags: ${h.exthFlags}")
        appendLine()
        appendLine("ReMeta")
        appendLine("------")
        appendLine("Format: $format")
        appendLine("Character Encoding: $characterEncoding")
        warnings.forEach { appendLine("Warning: $it") }
    }
}
