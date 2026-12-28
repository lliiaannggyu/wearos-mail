package com.tengwear.tengemail

import android.content.Intent

/**
 * 外部语音助手（TengBixby）指令入口。
 *
 * action: `com.tengwear.tengemail.action.VOICE_MAIL`
 * extras:
 *  - `mode`    : compose / search / unread / inbox / latest
 *  - `to`      : 收件人（compose）
 *  - `subject` : 主题（compose，可为空）
 *  - `body`    : 正文（compose，可为空）
 *  - `query`   : 搜索关键词（search）
 *
 * 只做页面预填与跳转，不自动发送邮件：发信必须由用户在手表上确认，
 * 避免语音误识别把内容发错人。
 */
object VoiceMail {
    const val ACTION = "com.tengwear.tengemail.action.VOICE_MAIL"
    const val EXTRA_MODE = "mode"
    const val EXTRA_TO = "to"
    const val EXTRA_SUBJECT = "subject"
    const val EXTRA_BODY = "body"
    const val EXTRA_QUERY = "query"

    const val MODE_COMPOSE = "compose"
    const val MODE_SEARCH = "search"
    const val MODE_UNREAD = "unread"
    const val MODE_INBOX = "inbox"
    const val MODE_LATEST = "latest"

    private val MODES = setOf(MODE_COMPOSE, MODE_SEARCH, MODE_UNREAD, MODE_INBOX, MODE_LATEST)

    data class Request(
        val mode: String,
        val to: String = "",
        val subject: String = "",
        val body: String = "",
        val query: String = "",
        val nonce: Long = System.nanoTime(),
    )

    fun parse(intent: Intent?): Request? {
        if (intent == null || intent.action != ACTION) return null
        val mode = intent.getStringExtra(EXTRA_MODE)?.trim()?.lowercase() ?: return null
        if (mode !in MODES) return null
        return Request(
            mode = mode,
            to = intent.getStringExtra(EXTRA_TO).orEmpty().trim(),
            subject = intent.getStringExtra(EXTRA_SUBJECT).orEmpty().trim(),
            body = intent.getStringExtra(EXTRA_BODY).orEmpty(),
            query = intent.getStringExtra(EXTRA_QUERY).orEmpty().trim(),
        )
    }
}
