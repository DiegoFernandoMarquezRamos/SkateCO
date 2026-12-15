package com.ud4.skateco.ui.components

import com.ud4.skateco.domain.model.BoundingBox
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MapBoundsNormalizationTest {

    @Test
    fun `normalizeCameraBounds returns world bbox when zoomed far out`() {
        val result = normalizeCameraBounds(
            zoom = 3.0,
            west = -25.0,
            south = 20.0,
            east = 25.0,
            north = 60.0
        )
        assertEquals(BoundingBox(-180.0, -85.0, 180.0, 85.0), result)
    }

    @Test
    fun `normalizeCameraBounds returns world bbox when crossing antimeridian`() {
        val result = normalizeCameraBounds(
            zoom = 6.0,
            west = 170.0,
            south = -30.0,
            east = -170.0,
            north = 30.0
        )
        assertEquals(BoundingBox(-180.0, -85.0, 180.0, 85.0), result)
    }

    @Test
    fun `normalizeCameraBounds returns world bbox when longitude span is at least 120 degrees`() {
        val result = normalizeCameraBounds(
            zoom = 5.5,
            west = -70.0,
            south = 10.0,
            east = 60.0,
            north = 55.0
        )
        assertEquals(BoundingBox(-180.0, -85.0, 180.0, 85.0), result)
    }

    @Test
    fun `normalizeCameraBounds preserves exact local bbox at city zoom`() {
        val result = normalizeCameraBounds(
            zoom = 12.0,
            west = -3.75,
            south = 40.38,
            east = -3.65,
            north = 40.46
        )
        assertEquals(BoundingBox(-3.75, 40.38, -3.65, 40.46), result)
    }
}
