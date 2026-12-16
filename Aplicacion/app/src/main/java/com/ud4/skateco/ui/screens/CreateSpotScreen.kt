package com.ud4.skateco.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ud4.skateco.ui.components.SpotPhoto
import com.ud4.skateco.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import com.ud4.skateco.ui.viewmodel.CreateSpotUiState
import com.ud4.skateco.ui.viewmodel.CreateSpotViewModel

/**
 * VISTA-04: Registrar / Añadir Nuevo Spot (Create Spot Form)
 * Integra subida multimedia Edge AI Ready, catálogo de obstáculos y estado del suelo.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateSpotScreen(
    onBackClick: () -> Unit = {},
    onSpotSaved: (String) -> Unit = {},
    viewModel: CreateSpotViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(uiState.savedSpotId) {
        uiState.savedSpotId?.let { savedId ->
            onSpotSaved(savedId)
        }
    }

    // Permiso de ubicación (GPS real, RF-07). Nunca se usan coordenadas simuladas.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            viewModel.refreshLocation()
        } else {
            viewModel.onPermissionDenied()
        }
    }

    val requestLocation = {
        if (hasLocationPermission(context)) {
            viewModel.refreshLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        requestLocation()
    }

    // Selector de galería (Photo Picker del sistema, sin permisos de almacenamiento)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val tempFile = copyPickedImageToCache(context, uri)
                    val outputFile = File(
                        File(context.filesDir, "spots").apply { mkdirs() },
                        "spot_${UUID.randomUUID()}.webp"
                    )
                    viewModel.processPhoto(tempFile, outputFile)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    viewModel.onPhotoPickFailed("No se pudo leer la imagen seleccionada")
                }
            }
        }
    }

    CreateSpotScreenContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onNameChanged = viewModel::onNameChanged,
        onDescriptionChanged = viewModel::onDescriptionChanged,
        onGroundStateSelected = viewModel::onGroundStateSelected,
        onToggleObstacle = viewModel::onToggleObstacle,
        onPickPhotoClick = {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onRefreshLocationClick = { requestLocation() },
        onSaveClick = { viewModel.saveSpot() }
    )
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private suspend fun copyPickedImageToCache(context: Context, uri: Uri): File =
    withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "pick_${UUID.randomUUID()}.tmp")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("No se pudo abrir la imagen seleccionada")
        input.use { source ->
            tempFile.outputStream().use { target -> source.copyTo(target) }
        }
        tempFile
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CreateSpotScreenContent(
    uiState: CreateSpotUiState,
    onBackClick: () -> Unit,
    onNameChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onGroundStateSelected: (String) -> Unit,
    onToggleObstacle: (String) -> Unit,
    onPickPhotoClick: () -> Unit,
    onRefreshLocationClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val spotName = uiState.name
    val spotDescription = uiState.description
    val selectedGroundState = uiState.groundState
    val selectedObstacles = uiState.selectedObstacles
    val hasPhotoSelected = uiState.localPhotoPath != null

    // Catálogo inmutable de tipos_obstaculo de PostgreSQL
    val availableObstacles = remember {
        listOf(
            "LEDGE" to "Bordillo / Cajón",
            "STAIRS" to "Escaleras",
            "HANDRAIL" to "Barandilla",
            "MANUAL_PAD" to "Manual Pad",
            "BANK" to "Plano Inclinado",
            "GAP" to "Gap / Salto",
            "BOWL" to "Bowl / Transición"
        )
    }

    val groundStates = listOf(
        Triple("LISO", "Liso", StatusSmooth),
        Triple("RUGOSO", "Rugoso", StatusRough),
        Triple("AGRIETADO", "Agrietado", StatusCracked)
    )

    Scaffold(
        containerColor = AsphaltDark,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Registrar Nuevo Spot",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = TextWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AsphaltDark
                )
            )
        },
        bottomBar = {
            // Botón Inferior Fijo de Guardar Spot
            Surface(
                color = AsphaltDark,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Button(
                        onClick = onSaveClick,
                        enabled = !uiState.isSaving && spotName.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UrethaneLime,
                            contentColor = LimeOnContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Guardar",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "GUARDAR SPOT",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // 1. Tarjeta de Subida de Fotos con Badge "Edge AI Ready"
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !uiState.isProcessingPhoto) { onPickPhotoClick() },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = ConcreteSurface
                ),
                border = BorderStroke(1.dp, if (hasPhotoSelected) UrethaneLime else SurfaceBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Badge "Edge AI Ready" en la esquina superior derecha
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ConcreteSurfaceVariant,
                        border = BorderStroke(1.dp, UrethaneLime.copy(alpha = 0.6f)),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI",
                                tint = UrethaneLime,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Edge AI Ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = UrethaneLime,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Contenido central de subida
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (hasPhotoSelected) 120.dp else 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ConcreteSurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                uiState.isProcessingPhoto -> CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = UrethaneLime,
                                    strokeWidth = 2.dp
                                )
                                hasPhotoSelected -> SpotPhoto(
                                    localPhotoPath = uiState.localPhotoPath,
                                    remotePhotoUrl = null,
                                    contentDescription = "Vista previa de la foto del spot",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    placeholder = {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Foto seleccionada",
                                            tint = UrethaneLime,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                )
                                else -> Icon(
                                    imageVector = Icons.Default.AddAPhoto,
                                    contentDescription = "Añadir Foto",
                                    tint = TextWhite,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = when {
                                uiState.isProcessingPhoto -> "Analizando y optimizando la foto..."
                                hasPhotoSelected -> "Foto lista (WebP sin metadatos). Toca para cambiarla"
                                else -> "Tocar para elegir una foto de la galería"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Edge AI descarta imágenes vacías y se eliminan GPS/EXIF antes de subirla",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )

                        uiState.errorMessage?.let { error ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 2. Campo Nombre del Spot
            Text(
                text = "NOMBRE DEL SPOT *",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            OutlinedTextField(
                value = spotName,
                onValueChange = onNameChanged,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text("Ej. Plaza de Colón, DIY Vallecas...", color = TextMuted) },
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

            Spacer(modifier = Modifier.height(18.dp))

            // 3. Campo Descripción
            Text(
                text = "DESCRIPCIÓN Y ACCESO",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            OutlinedTextField(
                value = spotDescription,
                onValueChange = onDescriptionChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text("Detalla el acceso, horarios recomendados, iluminación...", color = TextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ConcreteSurface,
                    unfocusedContainerColor = ConcreteSurface,
                    focusedBorderColor = UrethaneLime,
                    unfocusedBorderColor = SurfaceBorder,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 4. Selector de Estado del Suelo (CHECK: 'LISO', 'RUGOSO', 'AGRIETADO')
            Text(
                text = "ESTADO DEL SUELO (SUPERFICIE)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groundStates.forEach { (code, label, color) ->
                    val isSelected = selectedGroundState == code
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onGroundStateSelected(code) },
                        color = if (isSelected) ConcreteSurfaceVariant else ConcreteSurface,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) color else SurfaceBorder
                        )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(color)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) TextWhite else TextMuted,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 5. Selector Múltiple de Obstáculos Físicos
            Text(
                text = "OBSTÁCULOS EN EL SPOT (SELECCIÓN MÚLTIPLE)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableObstacles.forEach { (code, label) ->
                    val isSelected = selectedObstacles.contains(code)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onToggleObstacle(code) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = LimeOnContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else null,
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

            Spacer(modifier = Modifier.height(20.dp))

            // 6. Tarjeta Informativa de Geolocalización Detectada
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = ConcreteSurface),
                border = BorderStroke(1.dp, SurfaceBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "GPS",
                        tint = UrethaneLime,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.hasCoordinates) {
                                "Coordenadas fijadas por GPS real"
                            } else {
                                "Ubicación GPS pendiente"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                uiState.isLocating -> "Obteniendo ubicación..."
                                uiState.hasCoordinates -> String.format(
                                    Locale.US,
                                    "Lat: %.5f, Long: %.5f",
                                    uiState.latitude,
                                    uiState.longitude
                                )
                                else -> uiState.locationError ?: "Pulsa reintentar para obtener tu posición"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!uiState.hasCoordinates && uiState.locationError != null) DangerRed else TextMuted
                        )
                    }
                    TextButton(
                        onClick = onRefreshLocationClick,
                        enabled = !uiState.isLocating
                    ) {
                        Text(
                            text = if (uiState.hasCoordinates) "Actualizar" else "Reintentar",
                            color = UrethaneLime,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun CreateSpotScreenPreview() {
    SCOTheme {
        CreateSpotScreenContent(
            uiState = CreateSpotUiState(
                name = "Plaza de Colón",
                description = "Mítico spot con bordillos pulidos y suelo de granito."
            ),
            onBackClick = {},
            onNameChanged = {},
            onDescriptionChanged = {},
            onGroundStateSelected = {},
            onToggleObstacle = {},
            onPickPhotoClick = {},
            onRefreshLocationClick = {},
            onSaveClick = {}
        )
    }
}
