package com.ud4.skateco.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.model.SyncStatus
import com.ud4.skateco.ui.components.MapLibreMapView
import com.ud4.skateco.ui.components.SpotPhoto
import com.ud4.skateco.ui.theme.AsphaltDark
import com.ud4.skateco.ui.theme.ConcreteSurface
import com.ud4.skateco.ui.theme.ConcreteSurfaceVariant
import com.ud4.skateco.ui.theme.LimeOnContainer
import com.ud4.skateco.ui.theme.SCOTheme
import com.ud4.skateco.ui.theme.StarGold
import com.ud4.skateco.ui.theme.StatusCracked
import com.ud4.skateco.ui.theme.StatusRough
import com.ud4.skateco.ui.theme.StatusSmooth
import com.ud4.skateco.ui.theme.SurfaceBorder
import com.ud4.skateco.ui.theme.TextMuted
import com.ud4.skateco.ui.theme.TextWhite
import com.ud4.skateco.ui.theme.UrethaneLime
import com.ud4.skateco.ui.viewmodel.MapUiState
import com.ud4.skateco.ui.viewmodel.MapViewModel
import kotlinx.coroutines.launch

/**
 * VISTA-02: Mapa Principal y Explorador de Spots (Main Map & Explorer)
 * Integra MapLibre Native SDK (OpenFreeMap Dark) y Room SSOT via MapViewModel.
 */
@Composable
fun MapScreen(
    onSpotClick: (String) -> Unit = {},
    onCreateSpotClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    viewModel: MapViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            viewModel.onMyLocationClick()
        } else {
            viewModel.onPermissionDenied()
        }
    }

    LaunchedEffect(uiState.locationMessage) {
        uiState.locationMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onLocationMessageShown()
        }
    }

    MapScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onObstacleSelected = viewModel::onObstacleSelected,
        onSpotSelected = viewModel::onSpotSelected,
        onCameraBoundsChanged = viewModel::onCameraBoundsChanged,
        onSpotClick = onSpotClick,
        onCreateSpotClick = onCreateSpotClick,
        onMyLocationClick = {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.onMyLocationClick()
            } else {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        },
        mapContent = {
            MapLibreMapView(
                spots = uiState.spots,
                selectedSpotId = uiState.selectedSpotId,
                onSpotClick = viewModel::onSpotSelected,
                onCameraBoundsChanged = viewModel::onCameraBoundsChanged,
                modifier = Modifier.fillMaxSize(),
                centerRequest = uiState.centerRequest,
                onCenterRequestConsumed = viewModel::onCenterRequestConsumed
            )
        }
    )
}

@Composable
internal fun MapScreenContent(
    uiState: MapUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSearchQueryChanged: (String) -> Unit,
    onObstacleSelected: (String) -> Unit,
    onSpotSelected: (String) -> Unit,
    onCameraBoundsChanged: (BoundingBox) -> Unit,
    onSpotClick: (String) -> Unit,
    onCreateSpotClick: () -> Unit,
    onMyLocationClick: () -> Unit = {},
    mapContent: @Composable () -> Unit
) {
    val obstacleFilters = remember {
        listOf(
            "ALL" to "Todos",
            "LEDGE" to "Bordillo / Cajón",
            "STAIRS" to "Escaleras",
            "HANDRAIL" to "Barandilla",
            "MANUAL_PAD" to "Manual Pad",
            "BANK" to "Plano Inclinado",
            "GAP" to "Gap / Salto",
            "BOWL" to "Bowl / Transición"
        )
    }

    Scaffold(
        containerColor = AsphaltDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 140.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = onMyLocationClick,
                    containerColor = ConcreteSurface,
                    contentColor = TextWhite,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Mi Ubicación"
                    )
                }

                FloatingActionButton(
                    onClick = onCreateSpotClick,
                    containerColor = UrethaneLime,
                    contentColor = LimeOnContainer,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Añadir Spot",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            mapContent()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(vertical = 12.dp)
            ) {
                if (uiState.isOffline) {
                    Surface(
                        color = ConcreteSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "Modo sin conexión • Mostrando caché local",
                            style = MaterialTheme.typography.labelSmall,
                            color = UrethaneLime,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text(
                            text = "Buscar spot, plaza, bordillo...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Buscar",
                            tint = UrethaneLime
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Limpiar",
                                    tint = TextMuted
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ConcreteSurface,
                        unfocusedContainerColor = ConcreteSurface,
                        focusedBorderColor = UrethaneLime,
                        unfocusedBorderColor = SurfaceBorder,
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                ObstacleFilterBar(
                    filters = obstacleFilters,
                    selectedObstacle = uiState.selectedObstacle,
                    onObstacleSelected = onObstacleSelected,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            uiState.selectedSpot?.let { selectedSpot ->
                SpotPreviewCard(
                    spot = selectedSpot,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                    onDetailClick = { onSpotClick(selectedSpot.id) }
                )
            }
        }
    }
}

@Composable
private fun ObstacleFilterBar(
    filters: List<Pair<String, String>>,
    selectedObstacle: String,
    onObstacleSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val canScrollBackward by remember { derivedStateOf { listState.canScrollBackward } }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(
                start = if (canScrollBackward) 44.dp else 16.dp,
                end = if (canScrollForward) 44.dp else 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val fadeWidthPx = 36.dp.toPx()
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val fadeLeft = if (isRtl) canScrollForward else canScrollBackward
                    val fadeRight = if (isRtl) canScrollBackward else canScrollForward

                    if (fadeLeft && size.width > fadeWidthPx) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startX = 0f,
                                endX = fadeWidthPx
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fadeWidthPx, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    if (fadeRight && size.width > fadeWidthPx) {
                        val startX = size.width - fadeWidthPx
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = startX,
                                endX = size.width
                            ),
                            topLeft = Offset(startX, 0f),
                            size = Size(fadeWidthPx, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        ) {
            items(filters, key = { it.first }) { (code, label) ->
                val isSelected = selectedObstacle == code
                FilterChip(
                    selected = isSelected,
                    onClick = { onObstacleSelected(code) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = ConcreteSurface,
                        labelColor = TextMuted,
                        selectedContainerColor = UrethaneLime,
                        selectedLabelColor = LimeOnContainer
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = SurfaceBorder,
                        selectedBorderColor = UrethaneLime
                    )
                )
            }
        }

        // Indicador interactivo izquierdo cuando ya se ha desplazado
        AnimatedVisibility(
            visible = canScrollBackward,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp)
        ) {
            ScrollChevronPill(
                isForward = false,
                contentDescription = "Tipos de obstáculo anteriores",
                onClick = {
                    coroutineScope.launch {
                        listState.animateScrollBy(-220f)
                    }
                }
            )
        }

        // Indicador interactivo derecho cuando quedan chips ocultos
        AnimatedVisibility(
            visible = canScrollForward,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
        ) {
            ScrollChevronPill(
                isForward = true,
                contentDescription = "Más tipos de obstáculo",
                onClick = {
                    coroutineScope.launch {
                        listState.animateScrollBy(220f)
                    }
                }
            )
        }
    }
}

@Composable
private fun ScrollChevronPill(
    isForward: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = ConcreteSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, SurfaceBorder),
        shadowElevation = 4.dp,
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isForward) {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                },
                contentDescription = contentDescription,
                tint = UrethaneLime,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SpotPreviewCard(
    spot: Spot,
    modifier: Modifier = Modifier,
    onDetailClick: () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ConcreteSurface),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                SpotPhoto(
                    localPhotoPath = spot.localPhotoPath,
                    remotePhotoUrl = spot.remotePhotoUrl,
                    contentDescription = "Miniatura de ${spot.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    placeholder = {
                        Text(text = "🛹", fontSize = 32.sp)
                    }
                )

                val statusColor = when (spot.groundState) {
                    "LISO" -> StatusSmooth
                    "RUGOSO" -> StatusRough
                    else -> StatusCracked
                }

                Surface(
                    shape = RoundedCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                    color = statusColor,
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = spot.groundState,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spot.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = spot.obstacleLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = UrethaneLime
                    )

                    if (spot.syncStatus != SyncStatus.SINCRONIZADO) {
                        Text(
                            text = "• ${spot.syncStatus.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Rating",
                            tint = StarGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${spot.rating} (${spot.validationCount} GPS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextWhite
                        )
                    }

                    Button(
                        onClick = onDetailClick,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UrethaneLime,
                            contentColor = LimeOnContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            text = "Ver Spot",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun MapScreenPreview() {
    SCOTheme {
        MapScreenContent(
            uiState = MapUiState(
                spots = listOf(
                    Spot(
                        id = "spot-1",
                        name = "Plaza de Colón",
                        description = "Bordillos de granito",
                        obstacleCode = "LEDGE",
                        obstacleLabel = "Bordillo / Cajón",
                        groundState = "LISO",
                        latitude = 40.4253,
                        longitude = -3.6904,
                        rating = 4.8f,
                        validationCount = 42
                    )
                )
            ),
            onSearchQueryChanged = {},
            onObstacleSelected = {},
            onSpotSelected = {},
            onCameraBoundsChanged = {},
            onSpotClick = {},
            onCreateSpotClick = {},
            mapContent = { Box(modifier = Modifier.fillMaxSize().background(AsphaltDark)) }
        )
    }
}
