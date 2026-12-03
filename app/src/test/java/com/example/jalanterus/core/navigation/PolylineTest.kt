package com.example.jalanterus.core.navigation

import com.example.jalanterus.core.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTest {
    @Test fun decodesGoogleDocumentedExample() {
        assertEquals(
            listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453)),
            decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@"),
        )
    }
}
