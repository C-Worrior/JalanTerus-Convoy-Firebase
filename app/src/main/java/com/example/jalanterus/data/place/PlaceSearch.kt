package com.example.jalanterus.data.place

import android.content.Context
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Place
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.RectangularBounds
import com.google.android.libraries.places.api.net.SearchByTextRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import com.google.android.gms.maps.model.LatLng as GmsLatLng
import com.google.android.libraries.places.api.model.Place as GPlace

fun interface PlaceSearch {
    suspend fun search(query: String): CommandResult<List<Place>>
}

/** Places SDK (New) Text Search, biased to Malaysia (NAV-01). */
class GooglePlaceSearch(private val context: Context) : PlaceSearch {
    private val malaysia = RectangularBounds.newInstance(GmsLatLng(0.85, 99.6), GmsLatLng(7.4, 119.3))

    override suspend fun search(query: String): CommandResult<List<Place>> {
        if (!Places.isInitialized()) return CommandResult.Rejected("MISSING_API_KEY")
        return try {
            val request = SearchByTextRequest.builder(query, listOf(GPlace.Field.ID, GPlace.Field.DISPLAY_NAME, GPlace.Field.LOCATION))
                .setMaxResultCount(5)
                .setLocationBias(malaysia)
                .build()
            val places = Places.createClient(context).searchByText(request).await().places.mapNotNull { p ->
                val id = p.id ?: return@mapNotNull null
                val loc = p.location ?: return@mapNotNull null
                Place(id, p.displayName ?: id, LatLng(loc.latitude, loc.longitude))
            }
            CommandResult.Ok(places)
        } catch (e: ApiException) {
            CommandResult.Rejected("PLACES_ERROR", e.message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CommandResult.Rejected("PLACES_ERROR", e.message)
        }
    }
}
