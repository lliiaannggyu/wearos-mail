package com.tengwear.tengemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.wear.compose.foundation.SwipeToDismissBoxState
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.SwipeDismissableNavHostState
import androidx.wear.compose.navigation.composable as wearComposable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.compose.navigation.rememberSwipeDismissableNavHostState
import com.tengwear.tengemail.DeviceSupport
import com.tengwear.tengemail.EulaStore
import com.tengwear.tengemail.MailViewModel
import com.tengwear.tengemail.VoiceMail
import com.tengwear.tengemail.mail.MailAccount
import com.tengwear.tengemail.mail.MailFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WearMailApp(ambient: Boolean, vm: MailViewModel, onExit: () -> Unit) {
    // 使用协议：首次启动必须滑到底并同意，未同意前不进入任何邮箱页面。
    val appContext = LocalContext.current.applicationContext
    val eulaStore = remember { EulaStore(appContext) }
    var eulaAccepted by remember { mutableStateOf(eulaStore.isAccepted()) }

    // 设置页选的种子色 → 官方色阶 → 全局主题，改动即时生效并跨启动保持。
    val seed by vm.seedColor.collectAsState()
    val palette = remember(seed) { MailPalette(seed) }
    val voice by vm.voiceRequest.collectAsState()

    CompositionLocalProvider(LocalMailPalette provides palette) {
        // 全局低饱和暗色主题：primary 跟随用户自定义种子色
        MaterialTheme(colors = WearMailColors()) {
            if (!eulaAccepted) {
                EulaScreen(
                    onAccept = {
                        eulaStore.accept()
                        eulaAccepted = true
                    },
                    onDecline = onExit,
                )
                return@MaterialTheme
            }

            if (ambient) {
                AmbientScreen(vm)
                return@MaterialTheme
            }

            // 真 Wear OS 设备用官方 SwipeDismissableNavHost（原生右滑返回）；
            // 普通安卓设备改用标准 NavHost，避免 Wear 专有滑动容器依赖缺失的
            // 系统能力。两种容器共用同一份导航图。
            val isWatch = DeviceSupport.isWatch(LocalContext.current)
            val account by vm.account.collectAsState()
            val startDestination = if (account == null) "login" else "inbox"

            if (isWatch) {
                val nav: NavHostController = rememberSwipeDismissableNavController()
                // 把同一个 swipe state 交给 NavHost 与收件箱分页，让边缘右滑返回
                // 与分页左右滑互不干扰（Wear 官方 edgeSwipeToDismiss 协调方式）。
                val swipeState: SwipeToDismissBoxState = rememberSwipeToDismissBoxState()
                val navHostState: SwipeDismissableNavHostState =
                    rememberSwipeDismissableNavHostState(swipeState)
                AccountWatcher(account, nav)
                VoiceMailRouter(voice, vm, nav)
                SwipeDismissableNavHost(
                    navController = nav,
                    startDestination = startDestination,
                    state = navHostState,
                ) {
                    MailNavGraph(vm, nav, swipeState, useWearNavigator = true)
                }
            } else {
                val nav: NavHostController = rememberNavController()
                AccountWatcher(account, nav)
                VoiceMailRouter(voice, vm, nav)
                NavHost(
                    navController = nav,
                    startDestination = startDestination,
                ) {
                    MailNavGraph(vm, nav, null, useWearNavigator = false)
                }
            }
        }
    }
}

/** 登出或被踢回登录时清掉返回栈，避免右滑/返回键回到旧账号的收件箱。 */
@Composable
private fun AccountWatcher(account: MailAccount?, nav: NavHostController) {
    LaunchedEffect(account) {
        if (account == null && nav.currentDestination?.route != "login") {
            nav.navigate("login") {
                popUpTo(0) { inclusive = true }
            }
        }
    }
}

/**
 * 消费外部语音助手请求：协议已同意且非微光时才组合本组件，
 * 因此首次启动的 Eula 门禁不会被绕过；请求消费后即置空，避免重复跳转。
 */
@Composable
private fun VoiceMailRouter(
    req: VoiceMail.Request?,
    vm: MailViewModel,
    nav: NavHostController,
) {
    LaunchedEffect(req?.nonce) {
        val r = req ?: return@LaunchedEffect
        runCatching {
            when (r.mode) {
                VoiceMail.MODE_COMPOSE -> {
                    vm.prepareDraft(r.to, r.subject, r.body)
                    nav.navigate("compose") { launchSingleTop = true }
                }
                VoiceMail.MODE_SEARCH -> {
                    vm.setFilter(MailFilter.ALL)
                    vm.setQuery(r.query)
                    nav.navigate("search") { launchSingleTop = true }
                }
                VoiceMail.MODE_UNREAD -> {
                    vm.requestInboxPage(1)
                    nav.navigate("inbox") { launchSingleTop = true }
                }
                VoiceMail.MODE_INBOX -> {
                    vm.requestInboxPage(0)
                    nav.navigate("inbox") { launchSingleTop = true }
                }
                VoiceMail.MODE_LATEST -> {
                    val list = vm.emails.value
                    val target = list.firstOrNull { !it.isRead } ?: list.firstOrNull()
                    if (target != null) {
                        vm.open(target.uid)
                        nav.navigate("detail/${target.uid}") { launchSingleTop = true }
                    } else {
                        vm.requestInboxPage(0)
                        nav.navigate("inbox") { launchSingleTop = true }
                    }
                }
            }
        }
        vm.consumeVoiceRequest()
    }
}

/** 两种导航容器共用的路由表内容：保证手表与手机页面行为一致。 */
private fun NavGraphBuilder.MailNavGraph(
    vm: MailViewModel,
    nav: NavHostController,
    swipeState: SwipeToDismissBoxState?,
    useWearNavigator: Boolean,
) {
    if (useWearNavigator) {
        // SwipeDismissableNavHost 必须配套 androidx.wear.compose.navigation 的 composable：
        // 它把 destination 注册到 WearNavigator。误用 navigation-compose 的 composable 时
        // WearNavigator 返回栈为空，官方行为是仅打 warning 并显示空白屏（黑屏无内容）。
        wearComposable("login") { LoginScreen(vm, nav) }
        wearComposable("inbox") { InboxScreen(vm, nav, swipeState) }
        wearComposable("detail/{uid}") { entry ->
            val uid = entry.arguments?.getString("uid")?.toLongOrNull() ?: 0L
            DetailScreen(vm, nav, uid)
        }
        wearComposable("compose") { ComposeScreen(vm, nav) }
        wearComposable("search") { SearchScreen(vm, nav) }
        wearComposable("settings") { SettingsScreen(vm, nav) }
    } else {
        composable("login") { LoginScreen(vm, nav) }
        composable("inbox") { InboxScreen(vm, nav, swipeState) }
        composable("detail/{uid}") { entry ->
            val uid = entry.arguments?.getString("uid")?.toLongOrNull() ?: 0L
            DetailScreen(vm, nav, uid)
        }
        composable("compose") { ComposeScreen(vm, nav) }
        composable("search") { SearchScreen(vm, nav) }
        composable("settings") { SettingsScreen(vm, nav) }
    }
}

/**
 * 微光（Ambient / always-on）界面：纯黑底、白色时钟、无动画、低刷新，
 * 符合 Wear OS 微光模式规范。仅在具备 Wear 共享库的手表上会出现。
 */
@Composable
private fun AmbientScreen(vm: MailViewModel) {
    val unread by vm.unreadCount.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(time, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(6.dp))
            Text("TENG邮箱", color = Color(0xFFB0B0B0), fontSize = 12.sp)
            if (unread > 0) {
                Text("$unread 封未读", color = Color(0xFFB0B0B0), fontSize = 12.sp)
            }
        }
    }
}
