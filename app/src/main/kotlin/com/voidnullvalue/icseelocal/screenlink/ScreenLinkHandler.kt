package com.voidnullvalue.icseelocal.screenlink

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.voidnullvalue.icseelocal.ptz.PtzCommand
import com.voidnullvalue.icseelocal.storage.CameraStore
import com.voidnullvalue.icseelocal.ui.NavStack
import com.voidnullvalue.icseelocal.ui.Screen
import com.voidnullvalue.icseelocal.ui.live.LiveControlViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first

/** Digital zoom lives in the live screen's UI state; the TV handler forwards it here. */
object ScreenLinkBus {
    val zoom = MutableSharedFlow<String>(extraBufferCapacity = 8)
}

/** Executes a verified [LinkMessage] on the TV (main thread). */
@OptIn(UnstableApi::class)
suspend fun handleScreenLink(
    msg: LinkMessage,
    nav: NavStack,
    live: LiveControlViewModel,
    store: CameraStore,
): LinkReply {
    when (msg.cmd) {
        LinkCommand.HELLO -> return LinkReply(true, "Conectado con la TV.")
        LinkCommand.OPEN -> {
            val host = msg.host?.trim().orEmpty()
            val cams = store.cameras.first()
            val cam = cams.firstOrNull { it.host == host && it.channel == msg.channel }
                ?: cams.firstOrNull { it.host == host }
                ?: return LinkReply(
                    false,
                    "La TV no tiene guardada esta cámara. Añádela una vez en la TV con su usuario y contraseña.",
                )
            nav.popTo { it is Screen.CameraList }
            nav.push(Screen.LiveControl(cam.id))
            return LinkReply(true, "Abriendo ${cam.displayName} en la TV.")
        }
        LinkCommand.CLOSE -> {
            nav.popTo { it is Screen.CameraList }
            return LinkReply(true, "Vídeo cerrado en la TV.")
        }
    }
    if (nav.current !is Screen.LiveControl) return LinkReply(false, "Primero envía una cámara a la TV.")
    return when (msg.cmd) {
        LinkCommand.PTZ -> {
            val arg = msg.arg.orEmpty()
            if (arg == "stop") {
                live.onPtzUp()
            } else {
                val dir = PtzCommand.entries.firstOrNull { it.name == arg && it.name.startsWith("DIRECTION_") }
                    ?: return LinkReply(false, "Dirección no válida.")
                live.onPtzDown(dir)
            }
            LinkReply(true, "PTZ")
        }
        LinkCommand.ZOOM -> {
            val arg = msg.arg?.takeIf { it in setOf("in", "out", "reset") } ?: "in"
            ScreenLinkBus.zoom.tryEmit(arg)
            LinkReply(true, "Zoom")
        }
        LinkCommand.PHOTO -> { live.takeSnapshot(); LinkReply(true, "Foto guardada en la TV.") }
        LinkCommand.VIDEO -> {
            val wasRecording = live.recording.value
            live.toggleRecording()
            LinkReply(true, if (wasRecording) "Grabación detenida en la TV." else "Grabando en la TV.")
        }
        LinkCommand.AUDIO -> {
            val wasMuted = live.muted.value
            live.toggleMute()
            LinkReply(true, if (wasMuted) "Audio activado en la TV." else "Audio silenciado en la TV.")
        }
        LinkCommand.QUALITY -> {
            val wasMain = live.mainStream.value
            live.toggleStreamQuality()
            LinkReply(true, if (wasMain) "TV en SD (baja latencia)." else "TV en HD.")
        }
        else -> LinkReply(false, "Orden no reconocida.")
    }
}
