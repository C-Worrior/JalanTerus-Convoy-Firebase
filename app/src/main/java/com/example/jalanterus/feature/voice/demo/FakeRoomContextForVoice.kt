package com.example.jalanterus.feature.voice.demo

import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.Uid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Test fixture stand-in for AH SENG's RoomContext (guide §6.4). Fixed host + two members.
 * Delete or keep as a test double when the real one is merged.
 */
class FakeRoomContextForVoice : RoomContext {
    private val members = listOf(
        RoomMember("host", "Host (DANISH demo)", RoomRole.HOST, Participation.ACTIVE),
        RoomMember("m1", "Member 1", RoomRole.MEMBER, Participation.ACTIVE),
        RoomMember("m2", "Member 2", RoomRole.MEMBER, Participation.ACTIVE),
    )

    private val _currentUid = MutableStateFlow<Uid?>("m1")
    override val currentUid: StateFlow<Uid?> = _currentUid.asStateFlow()

    /** Demo "Acting as" switcher. */
    fun actAs(uid: String) {
        _currentUid.value = uid
    }

    override fun observeMembers(roomId: String): Flow<List<RoomMember>> = flowOf(members)
    override fun observeLocations(roomId: String): Flow<Map<Uid, LocationFix>> = flowOf(emptyMap())
    override fun observeRoute(roomId: String): Flow<SharedRoute?> = flowOf(null)
}
