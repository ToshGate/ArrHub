package com.arrhub.app.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Explore
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavBackStackEntry
import com.arrhub.app.ui.common.IconBadge
import com.arrhub.app.ui.common.Pill
import com.arrhub.app.ui.common.StatusDot
import com.arrhub.app.ui.theme.Accent
import com.arrhub.app.ui.theme.ArrHubTheme
import com.arrhub.app.ui.theme.success
import com.arrhub.app.ui.theme.tint
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.settings.AppSettings
import com.arrhub.app.di.LocalAppContainer
import com.arrhub.app.ui.arr.ArrScreen
import com.arrhub.app.ui.arr.ArrSearchScreen
import com.arrhub.app.ui.arr.ArrSearchViewModel
import com.arrhub.app.ui.arr.ArrViewModel
import com.arrhub.app.ui.arr.InteractiveSearchScreen
import com.arrhub.app.ui.arr.InteractiveSearchViewModel
import com.arrhub.app.ui.arr.MovieDetailScreen
import com.arrhub.app.ui.arr.MovieDetailViewModel
import com.arrhub.app.ui.arr.SeriesDetailScreen
import com.arrhub.app.ui.arr.SeriesDetailViewModel
import com.arrhub.app.data.manage.ProviderType
import com.arrhub.app.ui.manage.ProviderEditScreen
import com.arrhub.app.ui.manage.ProviderEditViewModel
import com.arrhub.app.ui.manage.ProviderListScreen
import com.arrhub.app.ui.manage.ProviderListViewModel
import com.arrhub.app.ui.manage.ServerSettingsScreen
import com.arrhub.app.ui.manage.ServerSettingsViewModel
import com.arrhub.app.ui.manage.SystemScreen
import com.arrhub.app.ui.manage.SystemViewModel
import com.arrhub.app.ui.qbit.QbitScreen
import com.arrhub.app.ui.qbit.QbitViewModel
import com.arrhub.app.ui.settings.SettingsScreen
import com.arrhub.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// ---------- Rotas type-safe ----------
@Serializable data object RadarrRoute
@Serializable data object SonarrRoute
@Serializable data object QbitRoute
@Serializable data object FilesRoute
@Serializable data object SettingsRoute
@Serializable data class SearchRoute(val kind: String)
@Serializable data class SeriesRoute(val id: Int)
@Serializable data class MovieRoute(val id: Int)

/** Definições do servidor (Radarr/Sonarr). */
@Serializable data class ServerRoute(val kind: String)
@Serializable data class ProvidersRoute(val kind: String, val type: String)
/** id > 0 = editar; id = 0 + implementation/preset = novo a partir do schema. */
@Serializable data class ProviderEditRoute(
    val kind: String,
    val type: String,
    val id: Int = 0,
    val implementation: String = "",
    val preset: String = "",
)
@Serializable data class SystemRoute(val kind: String)
@Serializable data object SeerrRoute
@Serializable data class SeerrMediaRoute(val type: String, val tmdbId: Int)
@Serializable data class SeerrBrowseRoute(val kind: String, val id: Int, val title: String)
@Serializable data class SeerrCollectionRoute(val kind: String)
@Serializable data object SeerrSettingsRoute

/** Pesquisa interativa. Inteiros a -1 = não usado (evita tipos nulos nas rotas). */
@Serializable data class InteractiveRoute(
    val kind: String,
    val title: String,
    val movieId: Int = -1,
    val seriesId: Int = -1,
    val seasonNumber: Int = -1,
    val episodeId: Int = -1,
)

enum class Section(val key: String, val label: String, val icon: ImageVector, val route: Any, val accent: Accent) {
    SEERR("seerr", "Seerr", Icons.Default.Explore, SeerrRoute, Accent.SEERR),
    RADARR("radarr", "Radarr", Icons.Default.Movie, RadarrRoute, Accent.RADARR),
    SONARR("sonarr", "Sonarr", Icons.Default.LiveTv, SonarrRoute, Accent.SONARR),
    QBIT("qbit", "qBittorrent", Icons.Default.CloudDownload, QbitRoute, Accent.QBIT),
    FILES("files", "Ficheiros", Icons.Default.Folder, FilesRoute, Accent.FILES),
    SETTINGS("settings", "Definições", Icons.Default.Settings, SettingsRoute, Accent.NEUTRAL);

    fun isConfigured(s: AppSettings?): Boolean = when (this) {
        RADARR -> s?.radarr?.isArrConfigured == true
        SONARR -> s?.sonarr?.isArrConfigured == true
        SEERR -> s?.seerr?.isArrConfigured == true
        QBIT -> s?.qbit?.isQbitConfigured == true
        FILES -> s?.filebrowser?.isFilesConfigured == true
        SETTINGS -> true
    }

    companion object {
        val services = listOf(SEERR, RADARR, SONARR, QBIT, FILES)

        /**
         * Ao abrir a app começa sempre no Seerr. Se o Seerr ainda não estiver configurado,
         * abre o primeiro serviço configurado (pela ordem do menu) ou as definições.
         */
        fun startFor(s: AppSettings): Section =
            services.firstOrNull { it.isConfigured(s) } ?: SETTINGS
    }
}

/** Cor de destaque do ecrã atual: âmbar no Radarr, ciano no Sonarr, verde no qBittorrent. */
private fun accentFor(entry: NavBackStackEntry?): Accent {
    val d = entry?.destination ?: return Accent.NEUTRAL
    fun byKind(kind: String) = if (kind == ArrKind.RADARR.name) Accent.RADARR else Accent.SONARR
    return when {
        d.hasRoute(RadarrRoute::class) || d.hasRoute(MovieRoute::class) -> Accent.RADARR
        d.hasRoute(SonarrRoute::class) || d.hasRoute(SeriesRoute::class) -> Accent.SONARR
        d.hasRoute(SeerrRoute::class) || d.hasRoute(SeerrMediaRoute::class) || d.hasRoute(SeerrBrowseRoute::class) || d.hasRoute(SeerrCollectionRoute::class) || d.hasRoute(SeerrSettingsRoute::class) -> Accent.SEERR
        d.hasRoute(QbitRoute::class) -> Accent.QBIT
        d.hasRoute(FilesRoute::class) -> Accent.FILES
        d.hasRoute(SearchRoute::class) -> byKind(entry.toRoute<SearchRoute>().kind)
        d.hasRoute(InteractiveRoute::class) -> byKind(entry.toRoute<InteractiveRoute>().kind)
        d.hasRoute(ServerRoute::class) -> byKind(entry.toRoute<ServerRoute>().kind)
        d.hasRoute(ProvidersRoute::class) -> byKind(entry.toRoute<ProvidersRoute>().kind)
        d.hasRoute(ProviderEditRoute::class) -> byKind(entry.toRoute<ProviderEditRoute>().kind)
        d.hasRoute(SystemRoute::class) -> byKind(entry.toRoute<SystemRoute>().kind)
        else -> Accent.NEUTRAL
    }
}

@Composable
fun AppShell(
    startSection: Section,
    initialSideNavExpanded: Boolean,
    incomingLink: String?,
    onLinkConsumed: () -> Unit,
) {
    val container = LocalAppContainer.current
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val accent = accentFor(backStack)
    // Secção ativa: o ecrã principal da secção ou, num ecrã interior (detalhe de série/filme,
    // pesquisa, definições do servidor…), a secção a que esse ecrã pertence (pela cor dele).
    val current = Section.entries.firstOrNull { s ->
        backStack?.destination?.hierarchy?.any { it.hasRoute(s.route::class) } == true
    } ?: Section.services.firstOrNull { it.accent == accent }

    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var sideExpanded by rememberSaveable { mutableStateOf(initialSideNavExpanded) }

    val goTo: (Section) -> Unit = { section ->
        nav.navigateToSection(section)
        scope.launch { drawerState.close() }
        container.appScope.launch { container.settings.update { it.copy(lastSection = section.key) } }
    }

    // Link magnet vindo de fora → abre o qBittorrent.
    LaunchedEffect(incomingLink) {
        if (incomingLink != null && current != Section.QBIT) nav.navigateToSection(Section.QBIT)
    }

    val onMenu: (() -> Unit)? = if (wide) null else ({ scope.launch { drawerState.open() } })

    val host: @Composable (Modifier) -> Unit = { modifier ->
        // O conteúdo herda a cor de destaque do serviço em que estás.
        ArrHubTheme(accent) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = modifier) {
                AppNavHost(
                    nav = nav,
                    start = startSection,
                    onMenu = onMenu,
                    onOpenSettings = { goTo(Section.SETTINGS) },
                    incomingLink = incomingLink,
                    onLinkConsumed = onLinkConsumed,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (wide) {
        // Tablets / dobráveis / landscape: menu lateral permanente, colapsável para rail.
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CollapsibleSideNav(
                current = current,
                expanded = sideExpanded,
                settings = settings,
                onToggle = {
                    sideExpanded = !sideExpanded
                    val v = sideExpanded
                    container.appScope.launch { container.settings.update { it.copy(sideNavExpanded = v) } }
                },
                onSelect = goTo,
            )
            host(Modifier.weight(1f))
        }
    } else {
        // Telemóvel: gaveta modal que desliza da esquerda (botão ☰ ou gesto).
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen || nav.previousBackStackEntry == null,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                ) {
                    DrawerContent(current, settings, goTo)
                }
            },
        ) {
            host(Modifier.fillMaxSize())
        }
    }
}

/** Logótipo: quadrado arredondado com o gradiente das três cores dos serviços. */
@Composable
private fun AppLogo(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3.2f))
            .background(Brush.linearGradient(listOf(Accent.RADARR.color, Accent.SONARR.color, Accent.QBIT.color))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Download, null, tint = Color(0xFF0B0D12), modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun DrawerContent(current: Section?, settings: AppSettings?, onSelect: (Section) -> Unit) {
    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Row(Modifier.padding(start = 8.dp, top = 24.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            AppLogo(44.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("ArrHub", style = MaterialTheme.typography.titleLarge)
                Text(
                    "O teu media center",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DrawerLabel("Serviços")
        Section.services.forEach { s -> NavRow(s, current == s, s.isConfigured(settings), onSelect) }
        Spacer(Modifier.height(16.dp))
        DrawerLabel("App")
        NavRow(Section.SETTINGS, current == Section.SETTINGS, configured = true, onSelect = onSelect)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DrawerLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun NavRow(section: Section, selected: Boolean, configured: Boolean, onSelect: (Section) -> Unit) {
    val accent = section.accent.tint()
    Surface(
        onClick = { onSelect(section) },
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(section.icon, accent, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                section.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (!configured) {
                Pill("Configurar", color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (section != Section.SETTINGS) {
                StatusDot(MaterialTheme.colorScheme.success)
            }
        }
    }
}

@Composable
private fun CollapsibleSideNav(
    current: Section?,
    expanded: Boolean,
    settings: AppSettings?,
    onToggle: () -> Unit,
    onSelect: (Section) -> Unit,
) {
    val width by animateDpAsState(if (expanded) 288.dp else 92.dp, label = "sideNavWidth")
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxHeight().width(width),
    ) {
        Column(Modifier.safeDrawingPadding().padding(vertical = 8.dp)) {
            IconButton(onClick = onToggle, modifier = Modifier.padding(start = 18.dp)) {
                Icon(
                    if (expanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Default.Menu,
                    contentDescription = if (expanded) "Colapsar menu" else "Expandir menu",
                )
            }
            AnimatedContent(
                targetState = expanded,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "sideNavContent",
            ) { isExpanded ->
                if (isExpanded) {
                    DrawerContent(current, settings, onSelect)
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AppLogo(40.dp)
                        Spacer(Modifier.height(4.dp))
                        Section.entries.forEach { s -> RailItem(s, current == s, onSelect) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailItem(section: Section, selected: Boolean, onSelect: (Section) -> Unit) {
    val accent = section.accent.tint()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = { onSelect(section) },
            shape = RoundedCornerShape(16.dp),
            color = if (selected) accent.copy(alpha = 0.18f) else Color.Transparent,
        ) {
            Box(Modifier.size(width = 56.dp, height = 40.dp), contentAlignment = Alignment.Center) {
                Icon(section.icon, section.label, tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            section.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun NavHostController.navigateToSection(section: Section) {
    navigate(section.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppNavHost(
    nav: NavHostController,
    start: Section,
    onMenu: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    incomingLink: String?,
    onLinkConsumed: () -> Unit,
    modifier: Modifier,
) {
    val container = LocalAppContainer.current
    NavHost(
        navController = nav,
        startDestination = start.route,
        modifier = modifier,
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 } },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 12 } },
    ) {
        composable<RadarrRoute> {
            val vm = viewModel { ArrViewModel(container.radarr) }
            ArrScreen(
                ArrKind.RADARR, vm, onMenu,
                onAdd = { nav.navigate(SearchRoute(ArrKind.RADARR.name)) },
                onOpenSettings = onOpenSettings,
                onOpenItem = { nav.navigate(MovieRoute(it.id)) },
                onOpenServerSettings = { nav.navigate(ServerRoute(ArrKind.RADARR.name)) },
            )
        }
        composable<MovieRoute> { entry ->
            val id = entry.toRoute<MovieRoute>().id
            val vm = viewModel { MovieDetailViewModel(container.radarr, id) }
            MovieDetailScreen(
                vm,
                onBack = { nav.popBackStack() },
                onInteractiveSearch = { title ->
                    nav.navigate(InteractiveRoute(ArrKind.RADARR.name, title, movieId = id))
                },
            )
        }
        composable<SonarrRoute> {
            val vm = viewModel { ArrViewModel(container.sonarr) }
            ArrScreen(
                ArrKind.SONARR, vm, onMenu,
                onAdd = { nav.navigate(SearchRoute(ArrKind.SONARR.name)) },
                onOpenSettings = onOpenSettings,
                onOpenItem = { nav.navigate(SeriesRoute(it.id)) },
                onOpenServerSettings = { nav.navigate(ServerRoute(ArrKind.SONARR.name)) },
            )
        }
        composable<SeriesRoute> { entry ->
            val id = entry.toRoute<SeriesRoute>().id
            val vm = viewModel { SeriesDetailViewModel(container.sonarr, id) }
            SeriesDetailScreen(
                vm,
                onBack = { nav.popBackStack() },
                onInteractiveSearch = { title, season, episode ->
                    nav.navigate(
                        InteractiveRoute(
                            ArrKind.SONARR.name, title,
                            seriesId = id, seasonNumber = season ?: -1, episodeId = episode ?: -1,
                        )
                    )
                },
            )
        }
        composable<InteractiveRoute> { entry ->
            val route = entry.toRoute<InteractiveRoute>()
            val kind = ArrKind.valueOf(route.kind)
            val vm = viewModel {
                val source = if (kind == ArrKind.RADARR) {
                    container.radarr.releaseSource(route.movieId, route.title)
                } else {
                    container.sonarr.releaseSource(
                        displayTitle = route.title,
                        seriesId = route.seriesId,
                        seasonNumber = route.seasonNumber.takeIf { it >= 0 },
                        episodeId = route.episodeId.takeIf { it >= 0 },
                    )
                }
                InteractiveSearchViewModel(source)
            }
            InteractiveSearchScreen(kind.label, vm, onBack = { nav.popBackStack() })
        }
        composable<SearchRoute> { entry ->
            val kind = ArrKind.valueOf(entry.toRoute<SearchRoute>().kind)
            val repo = if (kind == ArrKind.RADARR) container.radarr else container.sonarr
            val vm = viewModel { ArrSearchViewModel(repo) }
            ArrSearchScreen(kind, vm, onBack = { nav.popBackStack() })
        }
        composable<ServerRoute> { entry ->
            val kind = ArrKind.valueOf(entry.toRoute<ServerRoute>().kind)
            val vm = viewModel { ServerSettingsViewModel(container.manage(kind)) }
            ServerSettingsScreen(
                kind, vm,
                onBack = { nav.popBackStack() },
                onOpenType = { type -> nav.navigate(ProvidersRoute(kind.name, type.name)) },
                onOpenSystem = { nav.navigate(SystemRoute(kind.name)) },
            )
        }
        composable<ProvidersRoute> { entry ->
            val route = entry.toRoute<ProvidersRoute>()
            val kind = ArrKind.valueOf(route.kind)
            val type = ProviderType.valueOf(route.type)
            val vm = viewModel { ProviderListViewModel(container.manage(kind), type) }
            ProviderListScreen(
                kind, vm,
                onBack = { nav.popBackStack() },
                onOpen = { id -> nav.navigate(ProviderEditRoute(kind.name, type.name, id = id)) },
                onCreate = { t ->
                    nav.navigate(ProviderEditRoute(kind.name, type.name, implementation = t.implementation, preset = t.preset))
                },
            )
        }
        composable<ProviderEditRoute> { entry ->
            val route = entry.toRoute<ProviderEditRoute>()
            val kind = ArrKind.valueOf(route.kind)
            val type = ProviderType.valueOf(route.type)
            val vm = viewModel {
                ProviderEditViewModel(container.manage(kind), type, route.id, route.implementation, route.preset)
            }
            ProviderEditScreen(kind, vm, onBack = { nav.popBackStack() })
        }
        composable<SystemRoute> { entry ->
            val kind = ArrKind.valueOf(entry.toRoute<SystemRoute>().kind)
            val vm = viewModel { SystemViewModel(container.manage(kind)) }
            SystemScreen(kind, vm, onBack = { nav.popBackStack() })
        }
        composable<FilesRoute> {
            val vm = viewModel<com.arrhub.app.files.ui.AppViewModel>()
            com.arrhub.app.files.ui.FilesScreen(vm, onMenu, onOpenSettings)
        }
        composable<SeerrRoute> {
            val vm = viewModel { com.arrhub.app.ui.seerr.SeerrViewModel(container.seerr) }
            val movies = viewModel(key = "seerr-movies") { com.arrhub.app.ui.seerr.SeerrCatalogViewModel(container.seerr, com.arrhub.app.data.seerr.MOVIE) }
            val tv = viewModel(key = "seerr-tv") { com.arrhub.app.ui.seerr.SeerrCatalogViewModel(container.seerr, com.arrhub.app.data.seerr.TV) }
            com.arrhub.app.ui.seerr.SeerrScreen(
                vm, movies, tv, onMenu, onOpenSettings,
                onOpenMedia = { type, id -> nav.navigate(SeerrMediaRoute(type, id)) },
                onBrowse = { kind, id, title -> nav.navigate(SeerrBrowseRoute(kind.name, id, title)) },
                onCollection = { kind -> nav.navigate(SeerrCollectionRoute(kind.name)) },
                onOpenSeerrSettings = { nav.navigate(SeerrSettingsRoute) },
            )
        }
        composable<SeerrSettingsRoute> {
            val vm = viewModel { com.arrhub.app.ui.seerr.SeerrSettingsViewModel(container.seerr) }
            com.arrhub.app.ui.seerr.SeerrSettingsScreen(vm, onBack = { nav.popBackStack() })
        }
        composable<SeerrCollectionRoute> { entry ->
            val kind = com.arrhub.app.ui.seerr.CollectionKind.valueOf(entry.toRoute<SeerrCollectionRoute>().kind)
            val vm = viewModel { com.arrhub.app.ui.seerr.SeerrCollectionViewModel(container.seerr, kind) }
            com.arrhub.app.ui.seerr.SeerrCollectionScreen(
                vm,
                onBack = { nav.popBackStack() },
                onOpen = { e -> nav.navigate(SeerrBrowseRoute(kind.browse.name, e.id, e.name)) },
            )
        }
        composable<SeerrBrowseRoute> { entry ->
            val route = entry.toRoute<SeerrBrowseRoute>()
            val kind = com.arrhub.app.data.seerr.BrowseKind.valueOf(route.kind)
            val vm = viewModel { com.arrhub.app.ui.seerr.SeerrBrowseViewModel(container.seerr, kind, route.id) }
            com.arrhub.app.ui.seerr.SeerrBrowseScreen(
                title = route.title,
                subtitle = when (kind) {
                    com.arrhub.app.data.seerr.BrowseKind.TRENDING -> "Filmes e séries"
                    com.arrhub.app.data.seerr.BrowseKind.POPULAR_MOVIES,
                    com.arrhub.app.data.seerr.BrowseKind.UPCOMING_MOVIES -> "Filmes"
                    com.arrhub.app.data.seerr.BrowseKind.POPULAR_TV,
                    com.arrhub.app.data.seerr.BrowseKind.UPCOMING_TV -> "Séries"
                    com.arrhub.app.data.seerr.BrowseKind.MOVIE_GENRE -> "Filmes"
                    com.arrhub.app.data.seerr.BrowseKind.TV_GENRE -> "Séries"
                    com.arrhub.app.data.seerr.BrowseKind.STUDIO -> "Filmes do estúdio"
                    com.arrhub.app.data.seerr.BrowseKind.NETWORK -> "Séries do canal"
                },
                viewModel = vm,
                onBack = { nav.popBackStack() },
                onOpenMedia = { type, id -> nav.navigate(SeerrMediaRoute(type, id)) },
            )
        }
        composable<SeerrMediaRoute> { entry ->
            val route = entry.toRoute<SeerrMediaRoute>()
            val vm = viewModel { com.arrhub.app.ui.seerr.SeerrMediaViewModel(container.seerr, route.type, route.tmdbId) }
            com.arrhub.app.ui.seerr.SeerrMediaScreen(vm, onBack = { nav.popBackStack() })
        }
        composable<QbitRoute> {
            val vm = viewModel { QbitViewModel(container.qbit) }
            QbitScreen(vm, onMenu, onOpenSettings, incomingLink, onLinkConsumed)
        }
        composable<SettingsRoute> {
            val vm = viewModel { SettingsViewModel(container) }
            SettingsScreen(vm, onMenu)
        }
    }
}
