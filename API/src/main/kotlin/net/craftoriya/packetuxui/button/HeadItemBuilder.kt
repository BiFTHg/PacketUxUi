package net.craftoriya.packetuxui.button

import com.github.retrooper.packetevents.protocol.component.ComponentTypes
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemProfile
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import java.util.UUID

class HeadItemBuilder : ItemBuilder() {
    var base64: String = ""
    var profileName: String? = null
    var profileUuid: UUID? = null

    init {
        itemType = ItemTypes.PLAYER_HEAD
    }

    fun base64(texture: String): HeadItemBuilder {
        this.base64 = texture
        return this
    }

    fun profile(name: String? = null, uuid: UUID? = null): HeadItemBuilder {
        this.profileName = name
        this.profileUuid = uuid
        return this
    }

    override fun build(): ItemStack {
        val builder = buildBase()
        if (itemType == ItemTypes.PLAYER_HEAD && (base64.isNotEmpty() || profileName != null || profileUuid != null)) {
            val props = if (base64.isNotEmpty()) {
                listOf(ItemProfile.Property("textures", base64, null))
            } else {
                emptyList()
            }
            builder.component(ComponentTypes.PROFILE, ItemProfile(profileName, profileUuid, props))
        }
        return builder.build()
    }
}
