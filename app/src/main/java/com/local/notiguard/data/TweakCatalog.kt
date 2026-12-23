package com.local.notiguard.data

import com.local.notiguard.R
import com.local.notiguard.Txt
import com.local.notiguard.tr

/**
 * The curated command set for fixing slow notifications, background delivery and removing
 * China-ROM bloatware on Xiaomi/HyperOS. Every command here was recovered from the original
 * Xiaomi Toolkit command vault (the real, device-tested commands) and regrouped cleanly.
 *
 * All commands are executed via Shizuku (shell uid), so no root is required.
 */
object TweakCatalog {

    /**
     * System-wide setups. Each one is an on/off switch: [Tweak.steps] turn it on (applied, then
     * read back), [Tweak.revert] turns it off (the "settings delete …" / enable commands from the
     * original vault, i.e. back to ROM defaults). Status = every verify matches its expect.
     */
    val system: List<Tweak> = listOf(
        Tweak(
            id = "kill_freezer",
            title = Txt(R.string.text_disable_app_freezer),
            desc = Txt(R.string.text_stop_freezing_background_apps_the_main_cause_of_late_notification),
            battery = BatteryImpact.HIGH,
            // Only the global setting: ActivityManager observes it live and it overrides the
            // device_config default (verified on HyperOS 3 / Android 16: "use_freezer=false" in
            // `dumpsys activity`). The old device_config steps are rejected for the shell uid on
            // Android 16 ("must add flag to the allowlist"), so the switch could never read ON.
            steps = listOf(
                Step(
                    "settings put global cached_apps_freezer disabled",
                    "settings get global cached_apps_freezer", "disabled",
                ),
            ),
            revert = listOf("settings delete global cached_apps_freezer"),
        ),
        Tweak(
            id = "kill_adaptive_battery",
            title = Txt(R.string.text_disable_adaptive_battery_app_standby),
            desc = Txt(R.string.text_the_system_stops_putting_rarely_used_apps_to_sleep_standby),
            battery = BatteryImpact.MEDIUM,
            steps = listOf(
                Step(
                    "settings put global app_standby_enabled 0",
                    "settings get global app_standby_enabled", "0",
                ),
                Step(
                    "settings put global adaptive_battery_management_enabled 0",
                    "settings get global adaptive_battery_management_enabled", "0",
                ),
            ),
            revert = listOf(
                "settings delete global app_standby_enabled",
                "settings delete global adaptive_battery_management_enabled",
            ),
        ),
        Tweak(
            id = "disable_doze",
            title = Txt(R.string.text_disable_doze),
            desc = Txt(R.string.text_no_deep_idle_while_the_screen_is_off_turns_back_on_after_a_reboot),
            battery = BatteryImpact.HIGH,
            steps = listOf(
                Step(
                    "dumpsys deviceidle disable",
                    "dumpsys deviceidle enabled", "0",
                ),
            ),
            revert = listOf("dumpsys deviceidle enable"),
        ),
        Tweak(
            id = "gms_wakelock",
            title = Txt(R.string.text_keep_gms_phone_awake),
            desc = Txt(R.string.text_let_google_play_services_and_phone_hold_wakelocks_for_on_time_pus),
            battery = BatteryImpact.LOW,
            steps = listOf(
                Step(
                    "cmd appops set com.google.android.gms WAKE_LOCK allow",
                    explicitAllow("com.google.android.gms", "WAKE_LOCK"), "OK",
                ),
                Step(
                    "cmd appops set com.android.phone WAKE_LOCK allow",
                    explicitAllow("com.android.phone", "WAKE_LOCK"), "OK",
                ),
            ),
            revert = listOf(
                "cmd appops set com.google.android.gms WAKE_LOCK default",
                "cmd appops set com.android.phone WAKE_LOCK default",
            ),
        ),
        Tweak(
            id = "lockscreen_notifications",
            title = Txt(R.string.text_lock_screen_notifications),
            desc = Txt(R.string.text_show_notifications_and_private_content_on_the_lock_screen),
            battery = BatteryImpact.NONE,
            steps = listOf(
                Step(
                    "settings put secure lock_screen_show_notifications 1",
                    "settings get secure lock_screen_show_notifications", "1",
                ),
                Step(
                    "settings put secure lock_screen_allow_private_notifications 1",
                    "settings get secure lock_screen_allow_private_notifications", "1",
                ),
            ),
            // Off = hide private content only; notifications stay visible on the lock screen.
            revert = listOf("settings put secure lock_screen_allow_private_notifications 0"),
        ),
        Tweak(
            id = "mobile_data_always_on",
            title = Txt(R.string.text_disable_mobile_data_always_on),
            desc = Txt(R.string.text_do_not_keep_mobile_data_up_while_on_wi_fi),
            battery = BatteryImpact.SAVES,
            steps = listOf(
                Step(
                    "settings put global mobile_data_always_on 0",
                    "settings get global mobile_data_always_on", "0",
                ),
            ),
            revert = listOf("settings delete global mobile_data_always_on"),
        ),
    )

    /**
     * Prints OK when [op] is *explicitly* set to allow for [pkg]. For ops whose default mode is
     * already "allow" (WAKE_LOCK…), `appops get` shows "allow" after a revert to default too, so the
     * switch would never read OFF. `query-op` lists only explicitly set packages (Android 9+);
     * older ROMs without it fall back to `appops get`.
     */
    private fun explicitAllow(pkg: String, op: String) = listOf(
        "q=\$(cmd appops query-op $op allow 2>&1)",
        "case \"\$q\" in",
        // Match only error text, not package names ("*sage*" would hit com.android.messages).
        "  Error:*|*nknown\\ command*|*nknown\\ op*) cmd appops get $pkg $op 2>/dev/null | grep -q allow && echo OK || echo NO ;;",
        "  *) echo \"\$q\" | grep -qx '$pkg' && echo OK || echo NO ;;",
        "esac",
    ).joinToString("\n")

    // MIUI-only app-op probe: allow → OK, ignore/deny/unset → NO, unknown op (non-MIUI) → NA.
    private fun miuiOpProbe(op: Int) = listOf(
        "m=\$(cmd appops get %s $op 2>&1)",
        "case \"\$m\" in",
        "  *nknown*|*rror*|*xception*|*nvalid*) echo 'NA unsupported' ;;",
        "  *allow*) echo OK ;;",
        "  *ignore*|*deny*) echo NO ;;",
        "  *) echo 'NO default_off' ;;",
        "esac",
    ).joinToString("\n")

    // Generic app-op probe: blocked only when explicitly ignore/deny (default = allowed).
    private fun opNotBlockedProbe(vararg ops: String) = listOf(
        "m=\"\"",
        "for op in ${ops.joinToString(separator = SPACE)}; do m=\"\$m \$(cmd appops get %s \$op 2>&1)\"; done",
        "case \"\$m\" in *ignore*|*deny*) echo 'NO blocked' ;; *) echo OK ;; esac",
    ).joinToString("\n")

    private const val SPACE = " "

    // `pm list packages -U` first; dumpsys fallback. Android 16 renamed dumpsys "userId=" to "appId=".
    private const val UID_OF =
        "uid=\$(cmd package list packages -U '%s' 2>/dev/null | sed -n 's/^package:%s uid:\\([0-9][0-9]*\\).*/\\1/p' | head -n 1); " +
            "[ -n \"\$uid\" ] || uid=\$(dumpsys package '%s' | sed -n -e 's/.*userId=\\([0-9][0-9]*\\).*/\\1/p' -e 's/.*appId=\\([0-9][0-9]*\\).*/\\1/p' | head -n 1)"

    /**
     * Per-app health checks: read-only probes that tell whether each setting needed for
     * on-time notifications is turned on, plus an optional fix. "%s" = package.
     */
    val appChecks: List<AppCheck> = listOf(
        AppCheck(
            id = "notif",
            title = Txt(R.string.text_notification_permission),
            probe = listOf(
                "p=1",
                "if [ \"\$(getprop ro.build.version.sdk)\" -ge 33 ]; then",
                "  dumpsys package %s | grep -q 'POST_NOTIFICATIONS: granted=true' || p=0",
                "fi",
                "case \"\$(cmd appops get %s POST_NOTIFICATION 2>&1)\" in *ignore*|*deny*) p=0 ;; esac",
                "[ \$p = 1 ] && echo OK || echo 'NO notif_off'",
            ).joinToString("\n"),
            fix = "pm grant %s android.permission.POST_NOTIFICATIONS >/dev/null 2>&1; " +
                "cmd appops set %s POST_NOTIFICATION allow",
        ),
        AppCheck(
            id = "autostart",
            title = Txt(R.string.text_autostart),
            probe = miuiOpProbe(10008),
            fix = "cmd appops set %s 10008 allow",
        ),
        AppCheck(
            id = "background",
            title = Txt(R.string.text_background_run),
            probe = opNotBlockedProbe("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"),
            fix = "cmd appops set %s RUN_IN_BACKGROUND allow; cmd appops set %s RUN_ANY_IN_BACKGROUND allow",
        ),
        AppCheck(
            id = "battery",
            title = Txt(R.string.text_no_battery_optimization_doze_whitelist),
            probe = "dumpsys deviceidle whitelist | grep -q ',%s,' && echo OK || echo 'NO optimized'",
            fix = "dumpsys deviceidle whitelist +%s",
        ),
        AppCheck(
            id = "bucket",
            title = Txt(R.string.text_standby_bucket),
            probe = listOf(
                "b=\$(am get-standby-bucket %s 2>/dev/null | tr -d '\\r\\n ')",
                "case \"\$b\" in",
                "  5) echo 'OK exempted' ;; 10) echo 'OK active' ;;",
                "  20) echo 'NO working_set' ;; 30) echo 'NO frequent' ;; 40) echo 'NO rare' ;;",
                "  45) echo 'NO restricted' ;; 50) echo 'NO never' ;;",
                "  '') echo NA ;; *) echo \"NO \$b\" ;;",
                "esac",
            ).joinToString("\n"),
            fix = "am set-standby-bucket %s active",
        ),
        AppCheck(
            id = "wakelock",
            title = Txt(R.string.text_wakelock),
            probe = opNotBlockedProbe("WAKE_LOCK"),
            fix = "cmd appops set %s WAKE_LOCK allow",
        ),
        AppCheck(
            id = "bgdata",
            title = Txt(R.string.text_background_data),
            probe = listOf(
                UID_OF,
                "if [ -z \"\$uid\" ]; then echo NA",
                "elif cmd netpolicy list restrict-background-blacklist 2>/dev/null | grep -qw \"\$uid\"; then echo 'NO bgdata_blocked'",
                "elif cmd netpolicy list restrict-background-whitelist 2>/dev/null | grep -qw \"\$uid\"; then echo 'OK whitelist'",
                "elif cmd netpolicy get restrict-background 2>/dev/null | grep -q enabled; then echo 'NO data_saver'",
                "else echo OK",
                "fi",
            ).joinToString("\n"),
            fix = "$UID_OF; [ -n \"\$uid\" ] && " +
                "{ cmd netpolicy remove restrict-background-blacklist \"\$uid\" >/dev/null 2>&1; " +
                "cmd netpolicy add restrict-background-whitelist \"\$uid\"; }",
        ),
        AppCheck(
            id = "alive",
            title = Txt(R.string.text_not_stopped_disabled),
            probe = listOf(
                "l=\$(dumpsys package %s | grep -m 1 'User 0:')",
                "if pm list packages -d %s 2>/dev/null | grep -qx 'package:%s'; then echo 'NO disabled'",
                "else case \"\$l\" in",
                "  *suspended=true*) echo 'NO suspended' ;;",
                "  *stopped=true*) echo 'NO stopped' ;;",
                "  *) echo OK ;;",
                "esac; fi",
            ).joinToString("\n"),
            fix = "pm unsuspend --user 0 %s >/dev/null 2>&1; pm enable --user 0 %s >/dev/null 2>&1; true",
        ),
        AppCheck(
            id = "popup",
            title = Txt(R.string.text_open_windows_from_background_miui),
            probe = miuiOpProbe(10021),
            fix = "cmd appops set %s 10021 allow",
            optional = true,
        ),
        AppCheck(
            id = "lockscreen",
            title = Txt(R.string.text_show_on_lock_screen_miui),
            probe = miuiOpProbe(10020),
            fix = "cmd appops set %s 10020 allow",
            optional = true,
        ),
    )

    /** One script probing every [appChecks] entry for [pkg]; output = "@@id" + one result line each. */
    fun appCheckScript(pkg: String): String = appChecks.joinToString("\n") {
        "echo '@@${it.id}'\n{\n${it.probe.replace("%s", pkg)}\n} 2>/dev/null | head -n 1"
    }

    /** Parse [appCheckScript] output into a result per check id (missing → NA). */
    fun parseAppCheck(output: String): Map<String, CheckResult> {
        val raw = HashMap<String, String>()
        var cur: String? = null
        output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            when {
                line.startsWith("@@") -> cur = line.removePrefix("@@")
                cur != null -> { raw[cur!!] = line; cur = null }
            }
        }
        return appChecks.associate { c ->
            val line = raw[c.id]
            val token = line?.substringBefore(' ')
            val detail = line?.substringAfter(' ', "")?.trim().orEmpty()
            c.id to when (token) {
                "OK" -> CheckResult(CheckState.OK, detail)
                "NO" -> CheckResult(CheckState.FAIL, detail)
                else -> CheckResult(CheckState.NA, detail.ifEmpty { "unreadable" })
            }
        }
    }

    /** ids of [appChecks] that count toward the score and FIX (everything except optional ones). */
    val scoredChecks: Set<String> = appChecks.filter { !it.optional }.map { it.id }.toSet()

    /** Display text for a [CheckResult.detail] key, in the current language. */
    fun detailText(detail: String): String = DETAILS[detail]?.text ?: detail

    /** Probe detail keys → display text. Unlisted details (bucket names…) are shown as is. */
    private val DETAILS = mapOf(
        "unsupported" to Txt(R.string.text_not_supported_by_rom),
        "unreadable" to Txt(R.string.text_unreadable),
        "needs_shizuku" to Txt(R.string.text_needs_shizuku_to_read),
        "default_off" to Txt(R.string.text_default_off),
        "blocked" to Txt(R.string.text_blocked),
        "notif_off" to Txt(R.string.text_notifications_are_off),
        "optimized" to Txt(R.string.text_battery_optimized),
        "bgdata_blocked" to Txt(R.string.text_background_data_blocked),
        "data_saver" to Txt(R.string.text_blocked_by_data_saver),
        "disabled" to Txt(R.string.text_app_is_disabled),
        "suspended" to Txt(R.string.text_suspended),
        "stopped" to Txt(R.string.text_force_stopped_open_the_app_once),
    )

    /**
     * 38 China-ROM bloatware packages with Vietnamese/English labels, recovered from the original
     * app's catalog (same order/pairing as the original).
     */
    val bloatware: List<Bloat> = listOf(
        Bloat("com.miui.yellowpage", Txt(R.string.text_xiaomi_yellow_pages)),
        Bloat("com.miui.systemAdSolution", Txt(R.string.text_miui_ads)),
        Bloat("com.miui.analytics", Txt(R.string.text_analytics)),
        Bloat("com.miui.bugreport", Txt(R.string.text_bug_report)),
        Bloat("com.miui.miservice", Txt(R.string.text_services_feedback)),
        Bloat("com.miui.smsextra", Txt(R.string.text_sms_extra)),
        Bloat("com.miui.userguide", Txt(R.string.text_user_guide_cn)),
        Bloat("com.miui.translation.youdao", Txt(R.string.text_youdao_translation)),
        Bloat("com.miui.translation.kingsoft", Txt(R.string.text_kingsoft_translation)),
        Bloat("com.miui.translation.xmcloud", Txt(R.string.text_xiaomi_cloud_translation)),
        Bloat("com.miui.translationservice", Txt(R.string.text_translation_service)),
        Bloat("com.miui.voicetrigger", Txt(R.string.text_mi_ai_wake_word)),
        Bloat("com.iflytek.inputmethod.miui", Txt(R.string.text_iflytek_keyboard)),
        Bloat("com.xiaomi.aiasst.service", Txt(R.string.text_mi_ai_background_service)),
        Bloat("com.xiaomi.mibrain.speech", Txt(R.string.text_speech_recognition_cn)),
        Bloat("com.sohu.inputmethod.sogou.xiaomi", Txt(R.string.text_sogou_keyboard)),
        Bloat("com.miui.nextpay", Txt(R.string.text_xiaomi_payments)),
        Bloat("com.android.browser", Txt(R.string.text_mi_browser)),
        Bloat("com.miui.tsmclient", Txt(R.string.text_nfc_tsm_cn)),
        Bloat("com.miui.vsimcore", Txt(R.string.text_virtual_sim_cn)),
        Bloat("com.xiaomi.gamecenter.sdk.service", Txt(R.string.text_game_center_sdk)),
        Bloat("com.xiaomi.payment", Txt(R.string.text_mi_pay)),
        Bloat("com.xiaomi.simactivate.service", Txt(R.string.text_sim_activation_cn)),
        Bloat("com.xiaomi.miplay_client", Txt(R.string.text_mi_play_cn)),
        Bloat("com.mipay.wallet", Txt(R.string.text_mi_wallet)),
        Bloat("com.miui.newhome", Txt(R.string.text_news_feed_cn)),
        Bloat("com.miui.scanner", Txt(R.string.text_xiaomi_ai_scanner)),
        Bloat("com.baidu.input_mi", Txt(R.string.text_baidu_keyboard)),
        Bloat("com.xiaomi.translator", Txt(R.string.text_xiaomi_translator)),
        Bloat("com.xiaomi.youpin", Txt(R.string.text_youpin_shopping)),
        Bloat("com.xiaomi.smarthome", Txt(R.string.text_mi_home_smart_home)),
        Bloat("com.xiaomi.vipaccount", Txt(R.string.text_mi_community)),
        Bloat("com.xiaomi.jr", Txt(R.string.text_mi_finance)),
        Bloat("com.miui.compass", Txt(R.string.text_compass)),
        Bloat("com.miui.virtualsim", Txt(R.string.text_mi_roaming)),
        Bloat("com.android.email", Txt(R.string.text_mail_miui_email)),
        Bloat("com.duokan.reader", Txt(R.string.text_reader_books)),
        Bloat("com.unionpay.tsmservice.mi", Txt(R.string.text_unionpay_tsm_miui)),
    )

    // Safe uninstall: gỡ cho user 0; nếu MIUI chặn thì disable; nếu không disable được thì
    // suspend + chặn nền. Chạy nguyên khối như một script sh. "%1$s" = package.
    private fun uninstallScript() = listOf(
        "pm uninstall -k --user 0 %1\$s >/dev/null 2>&1",
        "if pm list packages %1\$s 2>/dev/null | grep -qx \"package:%1\$s\"; then",
        "  pm disable-user --user 0 %1\$s >/dev/null 2>&1",
        "  if pm list packages -d %1\$s 2>/dev/null | grep -qx \"package:%1\$s\"; then",
        "    echo '~ ${tr(R.string.text_miui_blocked_uninstall_disabled_instead)}'",
        "  else",
        "    pm suspend --user 0 %1\$s >/dev/null 2>&1",
        "    cmd appops set %1\$s RUN_IN_BACKGROUND ignore >/dev/null 2>&1",
        "    cmd appops set %1\$s WAKE_LOCK ignore >/dev/null 2>&1",
        "    am set-standby-bucket %1\$s restricted >/dev/null 2>&1",
        "    am force-stop %1\$s >/dev/null 2>&1",
        "    echo '~ ${tr(R.string.text_disable_and_suspend_failed_appops_restricted)}'",
        "  fi",
        "else",
        "  echo '${tr(R.string.text_removed)}'",
        "fi",
    ).joinToString("\n")

    // Restore: cài lại bằng install-existing + bật lại + trả appops về mặc định.
    private fun restoreScript() = listOf(
        "cmd package install-existing %1\$s >/dev/null 2>&1 || pm install-existing --user 0 %1\$s >/dev/null 2>&1",
        "pm enable --user 0 %1\$s >/dev/null 2>&1",
        "pm unsuspend --user 0 %1\$s >/dev/null 2>&1",
        "cmd appops set %1\$s RUN_IN_BACKGROUND default >/dev/null 2>&1",
        "cmd appops set %1\$s WAKE_LOCK default >/dev/null 2>&1",
        "am set-standby-bucket %1\$s active >/dev/null 2>&1",
        "if pm list packages %1\$s 2>/dev/null | grep -qx \"package:%1\$s\"; then echo '${tr(R.string.text_restored)}'; else echo '${tr(R.string.text_restore_failed)}'; fi",
    ).joinToString("\n")

    /** One shell script that safely removes [pkg] for the current user. */
    fun removeCommand(pkg: String): String = uninstallScript().replace("%1\$s", pkg)

    /** One shell script that restores a previously removed [pkg]. */
    fun restoreCommand(pkg: String): String = restoreScript().replace("%1\$s", pkg)
}
