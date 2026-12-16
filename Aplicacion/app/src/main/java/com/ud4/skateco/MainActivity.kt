package com.ud4.skateco

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ud4.skateco.data.session.SessionManager
import com.ud4.skateco.domain.model.UserRole
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.ud4.skateco.ui.screens.CreateSpotScreen
import com.ud4.skateco.ui.screens.LoginScreen
import com.ud4.skateco.ui.screens.MapScreen
import com.ud4.skateco.ui.screens.ProfileAdminScreen
import com.ud4.skateco.ui.screens.SpotDetailScreen
import com.ud4.skateco.ui.theme.ConcreteSurface
import com.ud4.skateco.ui.theme.SCOTheme
import com.ud4.skateco.ui.theme.TextMuted
import com.ud4.skateco.ui.theme.UrethaneLime
import kotlinx.serialization.Serializable

// ── Rutas de navegación ──────────────────────────────────────
@Serializable object LoginRoute
@Serializable object MapRoute
@Serializable data class SpotDetailRoute(val spotId: String)
@Serializable object CreateSpotRoute
@Serializable object ProfileRoute

// ── Destinos de la barra inferior ────────────────────────────
data class BottomNavItem(
    val label: String,
    val icon: ImageVector,
    val route: Any          // ruta type-safe (objeto @Serializable)
)

val bottomNavItems = listOf(
    BottomNavItem("Mapa", Icons.Default.Explore, MapRoute),
    BottomNavItem("Perfil", Icons.Default.Person, ProfileRoute)
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SCOTheme {
                SkateCOApp(sessionManager = sessionManager)
            }
        }
    }
}

@Composable
fun SkateCOApp(sessionManager: SessionManager) {
    val navController = rememberNavController()
    val sessionState by sessionManager.sessionState.collectAsStateWithLifecycle()
    val userRole = sessionState.role
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    // Mostrar bottom bar solo en las pantallas principales (Mapa y Perfil)
    val showBottomBar = currentDestination?.let { dest ->
        dest.hasRoute(MapRoute::class) || dest.hasRoute(ProfileRoute::class)
    } ?: false

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = ConcreteSurface) {
                    bottomNavItems.forEach { item ->
                        val selected = currentDestination?.hasRoute(item.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = UrethaneLime,
                                selectedTextColor = UrethaneLime,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = ConcreteSurface
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = LoginRoute,
            modifier = Modifier.padding(innerPadding)
        ) {
            // 1️⃣ Login → entra al Mapa tras iniciar sesión o como invitado
            composable<LoginRoute> {
                LoginScreen(
                    onAuthenticated = {
                        navController.navigate(MapRoute) {
                            popUpTo(LoginRoute) { inclusive = true }
                        }
                    }
                )
            }

            // 2️⃣ Mapa principal
            composable<MapRoute> {
                var showLoginRequiredDialog by remember { mutableStateOf(false) }

                if (showLoginRequiredDialog) {
                    AlertDialog(
                        onDismissRequest = { showLoginRequiredDialog = false },
                        containerColor = ConcreteSurface,
                        title = { Text("Inicia sesión para añadir spots") },
                        text = {
                            Text(
                                "El modo invitado es de solo lectura. Inicia sesión o crea una cuenta para registrar spots y validarlos."
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showLoginRequiredDialog = false
                                    navController.navigate(LoginRoute) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            ) {
                                Text("Iniciar sesión", color = UrethaneLime)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showLoginRequiredDialog = false }) {
                                Text("Ahora no", color = TextMuted)
                            }
                        }
                    )
                }

                MapScreen(
                    onSpotClick = { spotId ->
                        navController.navigate(SpotDetailRoute(spotId))
                    },
                    onCreateSpotClick = {
                        if (userRole == UserRole.USER || userRole == UserRole.ADMIN) {
                            navController.navigate(CreateSpotRoute)
                        } else {
                            showLoginRequiredDialog = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(ProfileRoute) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            // 3️⃣ Detalle de un Spot
            composable<SpotDetailRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<SpotDetailRoute>()
                SpotDetailScreen(
                    spotId = route.spotId,
                    onBackClick = { navController.popBackStack() }
                )
            }

            // 4️⃣ Crear nuevo Spot
            composable<CreateSpotRoute> {
                CreateSpotScreen(
                    onBackClick = { navController.popBackStack() },
                    onSpotSaved = { navController.popBackStack() }
                )
            }

            // 5️⃣ Perfil y Administración
            composable<ProfileRoute> {
                ProfileAdminScreen(
                    onSignOutClick = {
                        navController.navigate(LoginRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onSpotClick = { spotId ->
                        navController.navigate(SpotDetailRoute(spotId))
                    }
                )
            }
        }
    }
}
