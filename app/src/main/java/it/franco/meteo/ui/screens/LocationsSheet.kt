package it.franco.meteo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.franco.meteo.domain.model.SavedLocation
import it.franco.meteo.ui.theme.LocalMeteoPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationsSheet(
    savedLocations: List<SavedLocation>,
    searchResults: List<SavedLocation>,
    onSearch: (String) -> Unit,
    onSelectLocation: (SavedLocation) -> Unit,
    onAddFavorite: (SavedLocation) -> Unit,
    onRemoveFavorite: (Long) -> Unit,
    onRequestGps: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMeteoPalette.current
    var query by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgBottom,
        contentColor = palette.textPrimary,
        scrimColor = Color(0x99000000)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Località",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = {
                    onRequestGps()
                    onDismiss()
                }) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Usa GPS",
                        tint = palette.accent
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it)
                },
                placeholder = { Text("Cerca città...", color = palette.textMuted) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (query.length >= 2 && searchResults.isNotEmpty()) {
                    items(searchResults, key = { "${it.latitude}_${it.longitude}" }) { city ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.bgSurface)
                                .clickable {
                                    onAddFavorite(city)
                                    onDismiss()
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(city.name, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                                Text(
                                    text = listOf(city.region, city.country).filter { it.isNotBlank() }.joinToString(", "),
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(Icons.Rounded.Add, contentDescription = "Aggiungi", tint = palette.accent)
                        }
                    }
                } else {
                    items(savedLocations, key = { it.id }) { loc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.bgSurface)
                                .clickable {
                                    onSelectLocation(loc)
                                    onDismiss()
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (loc.isCurrentGps) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = "GPS",
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column {
                                    Text(loc.name, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                                    if (loc.region.isNotBlank()) {
                                        Text(loc.region, color = palette.textMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                            if (!loc.isCurrentGps && savedLocations.size > 1) {
                                IconButton(onClick = { onRemoveFavorite(loc.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Elimina",
                                        tint = palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
