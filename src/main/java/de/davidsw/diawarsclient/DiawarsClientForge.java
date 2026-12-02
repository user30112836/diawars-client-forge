package de.davidsw.diawarsclient;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkProtocol;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.slf4j.Logger;
/**
 * Forge port of the Fabric {@code DiawarsClient}.
 *
 * <p>Sends the same {@code diawars:client_info} payload as the Fabric mod right
 * after the client joins a server, so the Diawars Paper plugin can verify Forge
 * players exactly like Fabric players (see {@code ClientInfoListener} /
 * {@code ClientInfoStore} on the plugin).</p>
 *
 * <p>Wire format: {@code ServerboundCustomPayloadPacket} with id
 * {@code diawars:client_info} and a single {@code STRING_UTF8} JSON document.
 * Registered via Forge's {@code PayloadChannel} ({@code PLAY}/{@code SERVERBOUND})
 * with an {@code optional()} handshake so vanilla/Paper servers (which know
 * nothing about Forge channels) still accept the connection.</p>
 */
@Mod(DiawarsClientForge.MOD_ID)
public final class DiawarsClientForge {
    public static final String MOD_ID = "diawars_client";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();

    /**
     * Payload channel for the client_info packet.
     * Instance name ({@code diawars_client:main}) is only used for the Forge
     * handshake; the actual packet id is {@code diawars:client_info} via
     * {@link ClientInfoPayload#TYPE}, which is what the Paper plugin listens for.
     */
    private static final Channel<CustomPacketPayload> CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "main"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.SERVERBOUND)
            .add(
                    ClientInfoPayload.TYPE,
                    ClientInfoPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives this payload; only sends it.
                    }
            )
            .add(
                    ImagePayload.TYPE,
                    ImagePayload.CODEC,
                    (payload, context) -> {
                        // Client never receives image chunks; only sends them.
                    }
            )
            .add(
                    ImageRequestPayload.TYPE,
                    ImageRequestPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives image requests; only sends them.
                    }
            )
            .add(
                    ImageOfferPayload.TYPE,
                    ImageOfferPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives image offers; only sends them.
                    }
            )
            .add(
                    ImageCheckPayload.TYPE,
                    ImageCheckPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives name checks; only sends them.
                    }
            )
            .add(
                    ReportSubmitPayload.TYPE,
                    ReportSubmitPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives report submits; only sends them.
                    }
            )
            .add(
                    WhitelistRequestPayload.TYPE,
                    WhitelistRequestPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives whitelist requests; only sends them.
                    }
            )
            .add(
                    PlaytimeRequestPayload.TYPE,
                    PlaytimeRequestPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives playtime requests; only sends them.
                    }
            )
            .add(
                    HandshakePayload.TYPE,
                    HandshakePayload.CODEC,
                    (payload, context) -> {
                        // Client never receives handshake probes; only sends them.
                    }
            )
            .add(
                    MenuFetchPayload.TYPE,
                    MenuFetchPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives menu fetch; only sends it.
                    }
            )
            .add(
                    MenuActionPayload.TYPE,
                    MenuActionPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives menu action; only sends it.
                    }
            )
            .add(
                    MenuPreviewRequestPayload.TYPE,
                    MenuPreviewRequestPayload.CODEC,
                    (payload, context) -> {
                        // Client never receives preview requests; only sends them.
                    }
            )
            .add(
                    MenuPageSizePayload.TYPE,
                    MenuPageSizePayload.CODEC,
                    (payload, context) -> {
                        // Client never receives page size reports; only sends them.
                    }
            )
            .build();

    /**
     * Clientbound channel for the handshake: the plugin answers the mod's
     * {@code diawars:handshake} probe with an empty
     * {@code diawars:handshake_ack}, confirming that it is installed
     * (see {@link ServerHandshake}). Only sent unsolicited by nobody — the
     * mod keeps silent on foreign servers and re-probes on world changes.
     */
    private static final Channel<CustomPacketPayload> HANDSHAKE_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "handshake"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    HandshakeAckPayload.TYPE,
                    HandshakeAckPayload.CODEC,
                    (payload, context) -> context.enqueueWork(() -> ServerHandshake.onAck())
            )
            .build();

    /**
     * Clientbound channel for full-resolution image downloads: the server
     * answers {@code diawars:image_req} requests with chunked
     * {@code diawars:image_data} documents, which {@link ImageDownloader}
     * reassembles and swaps into map rendering. Upload offers
     * ({@code diawars:image_offer}) are answered with
     * {@code diawars:image_accept} and split name checks with
     * {@code diawars:image_check_ok} on the same channel.
     */
    private static final Channel<CustomPacketPayload> DATA_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "image_data"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    ImageDataPayload.TYPE,
                    ImageDataPayload.CODEC,
                    (payload, context) -> {
                        if (!ServerHandshake.isActive()) {
                            return;
                        }
                        context.enqueueWork(() ->
                                ImageDownloader.handleDataJson(Minecraft.getInstance(), payload.json()));
                    }
            )
            .add(
                    ImageAcceptPayload.TYPE,
                    ImageAcceptPayload.CODEC,
                    (payload, context) -> {
                        if (!ServerHandshake.isActive()) {
                            return;
                        }
                        context.enqueueWork(() ->
                                ImageUploader.handleAccept(payload.json()));
                    }
            )
            .add(
                    ImageCheckOkPayload.TYPE,
                    ImageCheckOkPayload.CODEC,
                    (payload, context) -> {
                        if (!ServerHandshake.isActive()) {
                            return;
                        }
                        context.enqueueWork(() ->
                                ImageUploader.handleCheckOk(payload.json()));
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:image_open} signal: the
     * server sends it when the player clicks the upload button in the images
     * menu, and the mod opens the upload UI on the next client tick.
     */
    private static final Channel<CustomPacketPayload> OPEN_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "image_open"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    ImageOpenPayload.TYPE,
                    ImageOpenPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingOpenUploadScreen = true;
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:text_input} signal: the
     * server sends it when the player clicks a menu entry that needs typed
     * input (bug report, vault invite/remove, event creation), and the mod
     * opens the text input dialog on the next client tick (see
     * {@link TextInputScreen}).
     */
    private static final Channel<CustomPacketPayload> TEXT_INPUT_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "text_input"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    TextInputPayload.TYPE,
                    TextInputPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingTextInputJson = payload.json();
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:screenshot} signal: the
     * server sends it when the reporter opts in via {@code /report shot}, and
     * the mod captures the current frame and uploads it as a report
     * attachment on the next client tick (see {@link ReportScreenshot}).
     */
    private static final Channel<CustomPacketPayload> SCREENSHOT_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "screenshot"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    ScreenshotPayload.TYPE,
                    ScreenshotPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingScreenshotJson = payload.json();
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:report_dialog} signal: the
     * server sends it when the player clicks the "Melden" main-menu button,
     * and the mod opens the report dialog on the next client tick (see
     * {@link ReportDialogScreen}).
     */
    private static final Channel<CustomPacketPayload> REPORT_DIALOG_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "report_dialog"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    ReportDialogPayload.TYPE,
                    ReportDialogPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingReportDialogJson = payload.json();
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:whitelist_dialog} signal:
     * the server sends it when the player clicks the "Erlaubte Mods"
     * main-menu button or runs /mods, and the mod opens the whitelist dialog
     * on the next client tick (see {@link WhitelistScreen}).
     */
    private static final Channel<CustomPacketPayload> WHITELIST_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "whitelist"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    WhitelistDialogPayload.TYPE,
                    WhitelistDialogPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingWhitelistDialogJson = payload.json();
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the {@code diawars:playtime_dialog} signal: the
     * server sends it when the player opens playtime stats, and the mod opens
     * the playtime screen on the next client tick (see {@link PlaytimeScreen}).
     */
    private static final Channel<CustomPacketPayload> PLAYTIME_DIALOG_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "playtime_dialog"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    PlaytimeDialogPayload.TYPE,
                    PlaytimeDialogPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingPlaytimeDialogJson = payload.json();
                        }
                    }
            )
            .build();

    /**
     * Clientbound channel for the player menu GUI: open signal and section data.
     */
    private static final Channel<CustomPacketPayload> MENU_CHANNEL = ChannelBuilder
            .named(Identifier.fromNamespaceAndPath(MOD_ID, "menu"))
            .optional()
            .networkProtocolVersion(1)
            .payloadChannel()
            .protocol(NetworkProtocol.PLAY)
            .flow(PacketFlow.CLIENTBOUND)
            .add(
                    MenuOpenPayload.TYPE,
                    MenuOpenPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            pendingMenuOpenJson = payload.json();
                        }
                    }
            )
            .add(
                    MenuDataPayload.TYPE,
                    MenuDataPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            context.enqueueWork(() -> handleMenuData(payload.json()));
                        }
                    }
            )
            .add(
                    MenuPreviewDataPayload.TYPE,
                    MenuPreviewDataPayload.CODEC,
                    (payload, context) -> {
                        if (ServerHandshake.isActive()) {
                            context.enqueueWork(() -> MenuPreviewCache.handleData(
                                    Minecraft.getInstance(), payload.json()));
                        }
                    }
            )
            .build();

    public DiawarsClientForge(FMLJavaModLoadingContext context) {
        LOGGER.info("Diawars Client (Forge) initialized.");
        // The handshake decides whether this server has the Diawars plugin —
        // every send path below checks ServerHandshake.isActive() first.
        ServerHandshake.init(
                () -> sendHandshakeProbe(),
                () -> {
                    // First confirmed probe per connection: announce the client.
                    sendClientInfo();
                });
        ImageDownloader.init(json -> {
            if (!canSendImages()) {
                return false;
            }
            sendImageRequest(json);
            return true;
        });
        ImageUploader.initOfferSender(json -> {
            if (!canSendImages()) {
                return false;
            }
            sendImageOffer(json);
            return true;
        });
        ImageUploader.initCheckSender(json -> {
            if (!canSendImages()) {
                return false;
            }
            return sendImageCheck(json);
        });
        // Report screenshots upload without a screen; failures go to chat.
        ImageUploader.initErrorFeedback(message -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().showDebugChat(Component.literal(message))));
        // Uploads prepare on the background thread; the offer send hops back
        // to the client thread through this hook.
        ImageUploader.initMainRunner(Minecraft.getInstance()::execute);
        ReportDialogScreen.initSubmitSender(json -> {
            if (!canSendImages()) {
                return false;
            }
            return sendReportSubmit(json);
        });
        WhitelistScreen.initRequestSender(json -> {
            if (!canSendImages()) {
                return false;
            }
            return sendWhitelistRequest(json);
        });
        MenuCache.init(
                json -> { if (!canSendImages()) return false; return sendMenuFetch(json); },
                json -> { if (!canSendImages()) return false; return sendMenuAction(json); },
                json -> { if (!canSendImages()) return false; return sendMenuPageSize(json); });
        MenuPreviewCache.init(json -> {
            if (!canSendImages()) return false;
            return sendMenuPreview(json);
        });
        // Small bottom-right progress overlay while an image upload runs
        // (see ImageUploadOverlay); renders nothing once everything is sent.
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().add(
                Identifier.withDefaultNamespace("diawars_image_upload_overlay"),
                (gg, deltaTracker) -> ImageUploadOverlay.extract(gg)));
    }

    /**
     * Set when the server asks us to open the upload UI (via the
     * {@code diawars:image_open} signal, e.g. from the images menu or
     * {@code /image upload}). The screen opens on the next client tick
     * because screen changes must not happen inside network handling.
     */
    public static volatile boolean pendingOpenUploadScreen;

    /**
     * JSON of the latest {@code diawars:text_input} dialog request; parsed and
     * opened on the next client tick, see {@link TextInputScreen}.
     */
    public static volatile String pendingTextInputJson;

    /**
     * JSON of the latest {@code diawars:screenshot} request; handled on the
     * next client tick because the capture must run on the render thread, see
     * {@link ReportScreenshot}.
     */
    public static volatile String pendingScreenshotJson;

    /**
     * JSON of the latest {@code diawars:report_dialog} dialog request; parsed
     * and opened on the next client tick, see {@link ReportDialogScreen}.
     */
    public static volatile String pendingReportDialogJson;

    /**
     * JSON of the latest {@code diawars:whitelist_dialog} dialog request;
     * parsed and opened on the next client tick, see {@link WhitelistScreen}.
     */
    public static volatile String pendingWhitelistDialogJson;

    /**
     * JSON of the latest {@code diawars:playtime_dialog} dialog request;
     * parsed and opened on the next client tick, see {@link PlaytimeScreen}.
     */
    public static volatile String pendingPlaytimeDialogJson;
    private static int playtimeRefreshIn;

    /** JSON of the latest {@code diawars:menu_open} request. */
    public static volatile String pendingMenuOpenJson;

    /** Sends one prepared {@code diawars:image} chunk over the current connection. */
    public static void sendImage(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return;
            }
            CHANNEL.send(new ImagePayload(json), minecraft.getConnection().getConnection());
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars image packet.", e);
        }
    }

    /**
     * Sends the serverbound handshake probe. Returns false when nothing
     * could be sent (disconnected), which keeps the probe handler simple.
     */
    private static boolean sendHandshakeProbe() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return false;
            }
            CHANNEL.send(new HandshakePayload(), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars handshake packet.", e);
            return false;
        }
    }

    /** Collects and sends the {@code diawars:client_info} document after the handshake confirmed the plugin. */
    private static void sendClientInfo() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return;
            }
            String json = ClientInfoCollector.collectAsJson();
            CHANNEL.send(new ClientInfoPayload(json), minecraft.getConnection().getConnection());
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars client_info packet.", e);
        }
    }

    /** Sends one {@code diawars:image_req} document over the current connection. */
    public static void sendImageRequest(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return;
            }
            CHANNEL.send(new ImageRequestPayload(json), minecraft.getConnection().getConnection());
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars image request packet.", e);
        }
    }

    /** Sends one {@code diawars:image_offer} document over the current connection. */
    public static void sendImageOffer(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return;
            }
            CHANNEL.send(new ImageOfferPayload(json), minecraft.getConnection().getConnection());
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars image offer packet.", e);
        }
    }

    /** Sends one {@code diawars:image_check} document over the current connection. */
    public static boolean sendImageCheck(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return false;
            }
            CHANNEL.send(new ImageCheckPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars image check packet.", e);
            return false;
        }
    }

    /** Sends one {@code diawars:report_submit} document over the current connection. */
    public static boolean sendReportSubmit(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return false;
            }
            CHANNEL.send(new ReportSubmitPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars report submit packet.", e);
            return false;
        }
    }

    /** Sends one {@code diawars:whitelist_request} document over the current connection. */
    public static boolean sendWhitelistRequest(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return false;
            }
            CHANNEL.send(new WhitelistRequestPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars whitelist request packet.", e);
            return false;
        }
    }

    public static boolean sendMenuFetch(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) return false;
            CHANNEL.send(new MenuFetchPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars menu fetch packet.", e);
            return false;
        }
    }

    public static boolean sendMenuAction(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) return false;
            CHANNEL.send(new MenuActionPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars menu action packet.", e);
            return false;
        }
    }

    public static boolean sendMenuPreview(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) return false;
            CHANNEL.send(new MenuPreviewRequestPayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars menu preview request.", e);
            return false;
        }
    }

    public static boolean sendMenuPageSize(String json) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) return false;
            CHANNEL.send(new MenuPageSizePayload(json), minecraft.getConnection().getConnection());
            return true;
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Failed to send diawars menu page size.", e);
            return false;
        }
    }

    private static void handleMenuData(String json) {
        try {
            JsonObject doc = GSON.fromJson(json, JsonObject.class);
            if (doc == null) return;
            String section = doc.has("section") && doc.get("section").isJsonPrimitive() ? doc.get("section").getAsString() : "";
            String filter = doc.has("filter") && doc.get("filter").isJsonPrimitive() ? doc.get("filter").getAsString() : "";
            JsonObject data = doc.has("data") && doc.get("data").isJsonObject() ? doc.getAsJsonObject("data") : new JsonObject();
            if (!section.isEmpty()) MenuCache.put(section, filter, data);
        } catch (Exception ignored) {
        }
    }

    /** Whether image chunks can currently be sent (plugin confirmed + connected). */
    public static boolean canSendImages() {
        if (!ServerHandshake.isActive()) {
            return false;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.getConnection() == null) {
                return false;
            }
            net.minecraft.network.Connection raw = minecraft.getConnection().getConnection();
            return raw != null && raw.isConnected();
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, value = Dist.CLIENT)
    public static class ClientEvents {
        @SubscribeEvent
        public static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
            // Only the state; the probe itself is sent by ServerHandshake.tick()
            // on the first world sighting, once any channel negotiation has
            // settled — the plugin answers the probe instantly, and an ack
            // sent before the client registered its receivable channels is
            // dropped server-side. client_info follows after the ack.
            ServerHandshake.onJoined();
        }

        @SubscribeEvent
        public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ServerHandshake.onDisconnected();
            ImageUploader.clearQueue();
            ImageDownloader.clearSession(Minecraft.getInstance());
            MenuCache.clear();
            MenuPreviewCache.clear(Minecraft.getInstance());
            MenuViewerIcons.clear();
            pendingMenuOpenJson = null;
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
            ServerHandshake.tick(Minecraft.getInstance());
            if (pendingOpenUploadScreen) {
                pendingOpenUploadScreen = false;
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.player != null) {
                    ImageUploadScreen uploadScreen = new ImageUploadScreen();
                    if (minecraft.gui.screen() instanceof MenuBaseScreen menu) uploadScreen.setParent(menu);
                    minecraft.gui.setScreen(uploadScreen);
                }
            }
            String pendingTextInput = pendingTextInputJson;
            if (pendingTextInput != null) {
                pendingTextInputJson = null;
                TextInputScreen textInputScreen = TextInputScreen.parseOrNull(pendingTextInput);
                if (textInputScreen != null && Minecraft.getInstance().player != null) {
                    if (Minecraft.getInstance().gui.screen() instanceof MenuBaseScreen menu) textInputScreen.setParent(menu);
                    Minecraft.getInstance().gui.setScreen(textInputScreen);
                }
            }
            String pendingReportDialog = pendingReportDialogJson;
            if (pendingReportDialog != null) {
                pendingReportDialogJson = null;
                ReportDialogScreen reportDialogScreen = ReportDialogScreen.parseOrNull(pendingReportDialog);
                if (reportDialogScreen != null && Minecraft.getInstance().player != null) {
                    if (Minecraft.getInstance().gui.screen() instanceof MenuBaseScreen menu) reportDialogScreen.setParent(menu);
                    Minecraft.getInstance().gui.setScreen(reportDialogScreen);
                }
            }
            String pendingWhitelistDialog = pendingWhitelistDialogJson;
            if (pendingWhitelistDialog != null) {
                pendingWhitelistDialogJson = null;
                WhitelistScreen whitelistScreen = WhitelistScreen.parseOrNull(pendingWhitelistDialog);
                if (whitelistScreen != null && Minecraft.getInstance().player != null) {
                    if (Minecraft.getInstance().gui.screen() instanceof MenuBaseScreen menu) whitelistScreen.setParent(menu);
                    Minecraft.getInstance().gui.setScreen(whitelistScreen);
                }
            }
            String pendingPlaytimeDialog = pendingPlaytimeDialogJson;
            if (pendingPlaytimeDialog != null) {
                pendingPlaytimeDialogJson = null;
                Minecraft mc = Minecraft.getInstance();
                if (mc.gui.screen() instanceof PlaytimeScreen playtimeScreen) {
                    playtimeScreen.update(pendingPlaytimeDialog);
                } else {
                    PlaytimeScreen playtimeScreen = PlaytimeScreen.parseOrNull(pendingPlaytimeDialog);
                    if (playtimeScreen != null && mc.player != null) {
                        if (mc.gui.screen() instanceof MenuBaseScreen menu) playtimeScreen.setParent(menu);
                        mc.gui.setScreen(playtimeScreen);
                    }
                }
            }
            Minecraft playtimeMc = Minecraft.getInstance();
            if (playtimeMc.gui.screen() instanceof PlaytimeScreen) {
                if (ServerHandshake.isActive() && playtimeMc.getConnection() != null) {
                    playtimeRefreshIn--;
                    if (playtimeRefreshIn <= 0) {
                        try {
                            CHANNEL.send(new PlaytimeRequestPayload(), playtimeMc.getConnection().getConnection());
                        } catch (Exception ignored) {
                        }
                        playtimeRefreshIn = 20;
                    }
                }
            } else {
                playtimeRefreshIn = 0;
            }
            String pendingScreenshot = pendingScreenshotJson;
            if (pendingScreenshot != null) {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.gui.screen() instanceof ReportDialogScreen) {
                    // The dialog that requested the screenshot is still on
                    // screen — wait so the capture shows the world, not the
                    // submit overlay.
                } else {
                    pendingScreenshotJson = null;
                    if (minecraft.player != null && minecraft.getConnection() != null) {
                        ReportScreenshot.handle(minecraft, pendingScreenshot);
                    }
                }
            }
            String pendingMenuOpen = pendingMenuOpenJson;
            if (pendingMenuOpen != null) {
                pendingMenuOpenJson = null;
                MenuScreens.open(Minecraft.getInstance(), pendingMenuOpen);
            }
            ImageDownloader.tick(Minecraft.getInstance());
            ImageUploader.tickOffer();
            if (ImageUploader.hasQueued() && canSendImages()) {                int sent = 0;
                while (sent < 8 && ImageUploader.hasQueued()) {
                    sendImage(ImageUploader.poll());
                    sent++;
                }
            }
            ImageUploader.tickBatch();
        }
    }
}
