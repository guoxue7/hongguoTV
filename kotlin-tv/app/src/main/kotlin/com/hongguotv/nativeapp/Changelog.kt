// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** safe8: in-app changelog. Newest first; add an entry every release. */
internal object Changelog {
    // safe12: every entry carries its release date, shown in the popup and history.
    val entries: List<Triple<String, String, List<String>>> = listOf(
        Triple("0.16.50-safe15", "2027-01-03", listOf(
            "修复进入应用左上角图标显示不全（图标留边并避开电视过扫描裁切区）",
            "剧集信息里始终显示热度与收藏数，读取失败会自动重试，不再空白",
            "收藏按钮只显示五角星与未收藏/已收藏，不再带「收藏」二字",
            "修复切换到下一季后底部「本季结束后播放」提示一直不消失",
            "发布前增加自动测试检查：测试不通过不发布新版",
            "播放时长按确认键以最快倍速（3×）播放，松开恢复原倍速；短按仍是暂停/打开菜单",
            "设置-播放新增「4K 显示」开关（默认关）：界面与视频按 4K 输出，片源最高 1080P 时为放大显示，非原生 4K 片源",
        )),
        Triple("0.16.49-safe14", "2027-01-01", listOf(
            "左下角切换账号图标改为两个重叠人头，与「我的」区分",
            "随心看右侧信息增加共几季；找剧、我的、首页热门发现的剧集显示热度；剧集详情显示热度与收藏数",
            "每季最后一集的下一季提示改为半透明、贴屏幕最底部，只显示 10 秒，不再挡字幕",
            "去掉所有点赞功能与显示",
            "「版本更新内容」改为「版本更新历史」",
            "修复观看历史同步进账号：上传不再被账号资料读取状态挡住，失败自动重试并提示，登录/切换后自动补传本机较新的历史",
            "修复剧集信息里点收藏后状态不立即更新",
            "暂停时恢复左上角集数/季数显示",
            "播放菜单中选集、倍速、清晰度、弹幕可用上下键选择、确认键执行；确认键进入选项窗口保留",
        )),
        Triple("0.16.48-safe13", "2026-12-31", listOf(
            "检查更新窗口增加网络不稳定提示；更新记录弹窗焦点直接落在「知道了」",
            "播放不流畅时先自动切换为尝试兼容硬解，小字提醒；仍不流畅再提示降低分辨率",
            "观看时预读缓存下一集，衔接更连续；缓存自动清理，空间不足时暂停缓存",
            "左上角集数/季数去掉橘色外框、字号减小、浅灰显示；剧集信息里点按可直接播放该集；播放更多设置也可开关",
            "随心看简化操作，右侧显示热度、收藏数、评论数；新增收藏与点赞（点赞保存在本机、随账号分区）",
        )),
        Triple("0.16.47-safe12", "2026-12-30", listOf(
            "弹幕里的 emoji 显示为图标，不再显示汉字占位",
            "更新记录每版加上更新日期",
            "检测到 2.4G WiFi 或网络不好时，弹窗建议降低分辨率（一次观看只弹一次），可开启自动降低",
            "每集开始左上角显示集数/季数（如 23/105集，3/8季）3 秒，设置-播放可关；剧集信息同步显示",
        )),
        Triple("0.16.46-safe11", "2026-12-28", listOf(
            "修复老盒子/老电视上剧集不显示、检查更新报证书错误：内置新版根证书",
        )),
        Triple("0.16.45-safe10", "2026-12-27", listOf(
            "剧集信息页「简介」与「评论与剧评」改为两个 TAB",
            "评论加载失败自动重试，不用再反复按确认",
            "评论与剧评字号减小，一屏显示更多",
            "相关剧集分两排：本剧所有季、其它相关剧集，均带海报与上线状态",
        )),
        Triple("0.16.44-safe9", "2026-12-27", listOf(
            "评论与剧评整合到剧集信息页面",
            "应用更名「红果TV」",
            "剧集信息按钮换新图标，与更多设置区分",
            "修复账号切换列表不能点击切换",
            "检查更新更稳定：失败自动重试，并可经 GitHub 官方接口备用查询",
        )),
        Triple("0.16.43-safe8", "2026-12-27", listOf(
            "左侧边栏最下方设置与账号上下对调位置",
            "点击账号在右侧显示账号切换菜单，直接切换；下方「...」进入账号设置",
            "跨季连播改为从红果相关作品查找下一季，修复「急诊摸鱼王」等剧集接不上",
            "新增剧集信息按钮：简介、集数与相关剧集（详情页与播放器）",
            "选集一次显示所有剧集，区分已观看与正在观看",
            "更新后显示版本更新内容，设置-关于应用可查看以往更新",
        )),
        Triple("0.16.42-safe7", "2026-12-26", listOf(
            "修复播完一季不接下一季、反而播放其他剧",
            "切换账号后直接打开首页",
        )),
        Triple("0.16.41-safe6", "2026-12-25", listOf(
            "账号切换时历史、收藏、搜索与首页等个性化信息全部同步",
            "桌面图标资源改名，解决电视桌面图标不更新",
        )),
        Triple("0.16.40-safe5", "2026-12-25", listOf(
            "切换账号立即生效",
            "看完整部后自动接相关剧单下一部默认开启",
            "更新下载并安装一次完成",
        )),
        Triple("0.16.39-safe4", "2026-12-25", listOf(
            "默认设置调整：自动降低清晰度关、弹幕字号 14、常驻播放进度开",
            "扫码移入设置；点击账号直接显示账号列表切换",
            "设置随账号同步；每次启动检查更新；检查更新移入关于应用",
        )),
        Triple("0.16.38-safe3", "2026-12-25", listOf(
            "改为 GitHub 编译发布，应用内自动检查更新（仅 GitHub 官方地址）",
            "应用更名「红果」，更换新图标",
            "切换及登录账号移到首页左侧边栏下部明显位置",
        )),
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences("changelog", Context.MODE_PRIVATE)

    /** Show what's-new once per version, on first launch after an update. */
    fun showWhatsNewIfUpdated(activity: Activity) {
        val current = BuildConfig.VERSION_NAME
        val prefs = prefs(activity)
        if (prefs.getString("lastSeenVersion", null) == current) return
        prefs.edit().putString("lastSeenVersion", current).apply()
        val entry = entries.firstOrNull { it.first == current } ?: return
        show(activity, "版本更新历史 · $current", listOf(entry))
    }

    fun showHistory(activity: Activity) =
        show(activity, "版本更新历史", entries)

    private fun show(activity: Activity, title: String, shown: List<Triple<String, String, List<String>>>) {
        val density = activity.resources.displayMetrics.density
        fun dp(n: Int) = (n * density).toInt()
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(14), dp(24), dp(14))
        }
        shown.forEach { (version, date, lines) ->
            content.addView(TextView(activity).apply {
                text = "$version · $date"
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(TvStyle.text)
                setPadding(0, dp(10), 0, dp(4))
            })
            lines.forEach { line ->
                content.addView(TextView(activity).apply {
                    text = "· $line"
                    textSize = 15f
                    setTextColor(TvStyle.muted)
                    setLineSpacing(dp(3).toFloat(), 1f)
                    setPadding(dp(8), dp(2), 0, dp(2))
                })
            }
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            addView(content)
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("知道了", null)
            .create()
        dialog.show()
        // safe13: focus lands directly on 知道了 so confirm works at once.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.post {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
        }
    }
}
