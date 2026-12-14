package com.example.safezonecuhk.model

/**
 * 事件類別。前後端都只接受這四種值，避免出現無法對應顏色的類型。
 */
object EventTypes {
    const val DANGER = "Danger"
    const val MAINTENANCE = "Maintenance"
    const val INFO = "Info"
    const val OTHER = "Other"

    val all = listOf(DANGER, MAINTENANCE, INFO, OTHER)

    /** 把任意字串（含大小寫差異）轉成標準值，未知類型一律歸為 Other。 */
    fun normalize(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return all.firstOrNull { it.equals(value, ignoreCase = true) } ?: OTHER
    }
}
