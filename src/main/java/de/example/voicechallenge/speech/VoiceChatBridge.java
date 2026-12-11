package de.example.voicechallenge.speech;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;

/** Anbindung an Simple Voice Chat: reicht jedes Mikrofon-Paket an die Erkennung weiter. */
public final class VoiceChatBridge implements VoicechatPlugin {

    private final SpeechService speech;

    public VoiceChatBridge(SpeechService speech) {
        this.speech = speech;
    }

    @Override
    public String getPluginId() {
        return "voice_challenge";
    }

    @Override
    public void initialize(VoicechatApi api) {
        speech.setVoiceApi(api);
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
    }

    /** Laeuft auf dem Netzwerk-Thread von Simple Voice Chat - hier nur weiterreichen. */
    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null || sender.getPlayer() == null) {
            return;
        }
        speech.onMicrophone(sender.getPlayer().getUuid(), event.getPacket().getOpusEncodedData());
    }
}
