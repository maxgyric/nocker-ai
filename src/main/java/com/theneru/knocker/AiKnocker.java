package com.theneru.knocker;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.net.KnockerActionPayload;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ChatMessage;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.registry.Registry;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.minecraft.text.HoverEvent;
import net.minecraft.util.Identifier;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.util.math.random.Random;
import net.minecraft.registry.Registries;
import net.minecraft.text.ClickEvent.Action;

import net.minecraft.world.Heightmap.Type;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AiKnocker implements ModInitializer {
    public static final String MOD_ID = "aiknocker";
    public static final Logger LOGGER = LoggerFactory.getLogger("aiknocker");
    public static final EntityType<KnockerEntity> KNOCKER = (EntityType<KnockerEntity>)Registry.register(
        Registries.ENTITY_TYPE,
        Identifier.of("aiknocker", "knocker"),
        FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, KnockerEntity::new).dimensions(EntityDimensions.fixed(0.6F, 1.8F)).build()
    );
    private static final Map<UUID, Integer> pendingSpawnChecks = new HashMap<>();
    private static final Map<UUID, Long> respawnAt = new HashMap<>();
    private static final Map<UUID, Integer> missingChecks = new HashMap<>();
    public static final String POINTS_TAG = "aiknocker_pts_";
    public static final String DEAD_TAG = "aiknocker_dead";
    public static volatile MinecraftServer server;
    public static final String TG_LINK = "https://t.me/vesperlorngame";
    public static boolean lastSpotIsTree = false;

    public void onInitialize() {
        KnockerConfig.load();
        ModSounds.init();
        FabricDefaultAttributeRegistry.register(KNOCKER, KnockerEntity.createKnockerAttributes());
        this.registerCommands();
        PayloadTypeRegistry.playC2S().register(KnockerActionPayload.ID, KnockerActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(KnockerActionPayload.ID, (payload, context) -> context.server().execute(() -> {
                ServerPlayerEntity player = context.player();
                KnockerEntity knocker = findKnocker(player);
                if (knocker == null) {
                    player.sendMessage(Text.literal("§8...его здесь нет."), true);
                } else {
                    knocker.getActions().perform(player, payload.action());
                }
            }));
        ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted)srv -> {
            server = srv;
            KnockerMemoryStore.clearCache();
            KnockerAISetup.onServerStarted(srv);
            com.theneru.knocker.ai.AiClient.ping().thenRun(com.theneru.knocker.ai.AiClient::warmUp);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register((ServerStopped)srv -> {
            server = null;
            KnockerMemoryStore.clearCache();
            KnockerAISetup.onServerStopped();
        });
        ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
            pendingSpawnChecks.put(handler.getPlayer().getUuid(), 100);
            welcome(handler.getPlayer());
        });
        ServerTickEvents.END_SERVER_TICK.register(AiKnocker::tickSpawnChecks);
        ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, server) -> {
            KnockerEntity knocker = findKnocker(handler.getPlayer());
            if (knocker != null) {
                knocker.getObserver().onPlayerLeft();
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) {
                KnockerEntity knocker = findKnocker(player);
                if (knocker != null && knocker.distanceTo(player) < 128.0F) {
                    knocker.onPlayerDied(player, source);
                }
            }
        });
        UseBlockCallback.EVENT.register((UseBlockCallback)(player, world, hand, hitResult) -> {
            if (!world.isClient() && world instanceof ServerWorld serverWorld) {
                BlockPos pos = hitResult.getBlockPos();

                for (KnockerEntity knocker : serverWorld.getEntitiesByType(KNOCKER, k -> k.isAlive())) {
                    if (knocker.getItems().isStash(pos)) {
                        knocker.getItems().onStashOpened(player);
                    }
                }
            }

            return ActionResult.PASS;
        });
        ServerMessageEvents.CHAT_MESSAGE.register((ChatMessage)(message, sender, params) -> {
            String text = message.getContent().getString();
            sender.getServer().execute(() -> {
                KnockerEntity knocker = findKnocker(sender);
                if (knocker != null) {
                    boolean all = "all".equals(KnockerConfig.multiplayerMode);
                    boolean near = knocker.getWorld() == sender.getWorld() && knocker.distanceTo(sender) <= 64.0F;
                    if (knocker.isChosen(sender) || all && near) {
                        knocker.handlePlayerMessage(sender, text);
                    } else if (!all) {
                        knocker.handleStranger(sender, text);
                    }
                }
            });
        });
        LOGGER.info("AI Knocker загружен");
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT
            .register(
                (CommandRegistrationCallback)(dispatcher, registryAccess, environment) -> {
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("spawnknocker").requires(src -> src.hasPermissionLevel(2)))
                            .executes(context -> {
                                ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                                if (player == null) {
                                    return 0;
                                } else {
                                    KnockerEntity existing = findKnocker(player);
                                    if (existing != null) {
                                        existing.comeTo(player);
                                        ((ServerCommandSource)context.getSource())
                                            .sendFeedback(() -> Text.literal("§aКнокер уже есть — теперь он рядом."), false);
                                    } else {
                                        spawnNear(player, 2.0);
                                        ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§aКнокер появился!"), false);
                                    }

                                    return 1;
                                }
                            })
                    );
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("obsession").requires(src -> src.hasPermissionLevel(2)))
                            .then(CommandManager.argument("value", IntegerArgumentType.integer(0, 1000)).executes(context -> {
                                int value = IntegerArgumentType.getInteger(context, "value");
                                ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                                if (player == null) {
                                    return 0;
                                } else {
                                    KnockerEntity knocker = findKnocker(player);
                                    if (knocker == null) {
                                        knocker = spawnNear(player, 2.0);
                                    }

                                    knocker.setObsessionPoints(value);
                                    if (knocker.distanceTo(player) > 50.0F) {
                                        knocker.comeTo(player);
                                    }

                                    ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§6Очки одержимости: " + value), false);
                                    return 1;
                                }
                            }))
                    );
                    dispatcher.register((LiteralArgumentBuilder)CommandManager.literal("knockerdiag").executes(context -> {
                        ServerCommandSource source = (ServerCommandSource)context.getSource();
                        com.theneru.knocker.ai.AiClient.ping().thenRun(() -> source.getServer().execute(() -> {
                            for (String line : com.theneru.knocker.ai.AiDiagnostics.lines()) {
                                source.sendFeedback(() -> Text.literal(line), false);
                            }
                        }));
                        return 1;
                    }));
                    dispatcher.register((LiteralArgumentBuilder)CommandManager.literal("knockerchat").executes(context -> {
                        ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                        if (player == null) {
                            return 0;
                        }
                        String summary = KnockerMemoryStore.summary(player.getUuid());
                        int total = KnockerMemoryStore.historySize(player.getUuid());
                        player.sendMessage(Text.literal("§d--- Разговор с Кнокером: " + total + " реплик в памяти ---"), false);
                        if (!summary.isBlank()) {
                            player.sendMessage(Text.literal("§7Раньше: §f" + summary), false);
                        }
                        for (String[] m : KnockerMemoryStore.window(player.getUuid(), 20, 100000)) {
                            player.sendMessage(Text.literal(("user".equals(m[0]) ? "§7Ты: §f" : "§5Кнокер: §f") + m[1]), false);
                        }
                        return 1;
                    }));
                    dispatcher.register((LiteralArgumentBuilder)CommandManager.literal("knockerstate").executes(context -> {
                        ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                        KnockerEntity knocker = player == null ? null : findKnocker(player);
                        if (knocker == null) {
                            ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§8...его здесь нет."), false);
                            return 0;
                        }
                        for (String line : com.theneru.knocker.ai.MindReport.lines(knocker, player)) {
                            player.sendMessage(Text.literal(line), false);
                        }
                        return 1;
                    }));
                    dispatcher.register((LiteralArgumentBuilder)CommandManager.literal("knockermemory").executes(context -> {
                        ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                        if (player == null) {
                            return 0;
                        } else {
                            List<String> diary = KnockerMemoryStore.diary(player.getUuid());
                            player.sendMessage(Text.literal("§7--- Дневник Кнокера (" + diary.size() + ") ---"), false);
                            if (diary.isEmpty()) {
                                player.sendMessage(Text.literal("§8пока пусто: дневник пишется, когда разговор становится длинным"), false);
                            }

                            for (String fact : diary) {
                                player.sendMessage(Text.literal("§7- " + fact), false);
                            }

                            return 1;
                        }
                    }));
                    dispatcher.register((LiteralArgumentBuilder)CommandManager.literal("knockerforget").executes(context -> {
                        ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                        if (player == null) {
                            return 0;
                        } else {
                            KnockerMemoryStore.forget(player.getUuid());
                            ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§7Кнокер всё забыл... или делает вид."), false);
                            return 1;
                        }
                    }));
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("knockerreset").requires(src -> src.hasPermissionLevel(2)))
                            .executes(context -> {
                                ServerPlayerEntity player = ((ServerCommandSource)context.getSource()).getPlayer();
                                if (player == null) {
                                    return 0;
                                } else {
                                    player.removeCommandTag("aiknocker_gone");
                                    player.removeCommandTag("aiknocker_dead");
                                    KnockerMemoryStore.setWorldChosen(player.getUuid());
                                    KnockerMemoryStore.forget(player.getUuid());
                                    player.getCommandTags().removeIf(t -> t.startsWith("aiknocker_pts_"));
                                    respawnAt.remove(player.getUuid());
                                    KnockerEntity old = findKnocker(player);
                                    if (old != null) {
                                        old.discard();
                                    }

                                    spawnNear(player, 2.0);
                                    ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§aКнокер вернулся. Всё сначала."), false);
                                    return 1;
                                }
                            })
                    );
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("knockerai")
                                        .requires(src -> src.hasPermissionLevel(2) || src.getServer().isSingleplayer() && src.getPlayer() != null))
                                    .then(
                                        CommandManager.literal("install")
                                            .executes(
                                                context -> {
                                                    KnockerAISetup.startInstall();
                                                    ((ServerCommandSource)context.getSource())
                                                        .sendFeedback(
                                                            () -> Text.literal("§5Кнокер просыпается... §7ИИ скачивается в фоне, можно играть."),
                                                            false
                                                        );
                                                    return 1;
                                                }
                                            )
                                    ))
                                .then(
                                    CommandManager.literal("no")
                                        .executes(
                                            context -> {
                                                KnockerAISetup.decline();
                                                ((ServerCommandSource)context.getSource())
                                                    .sendFeedback(
                                                        () -> Text.literal(
                                                                "§7Хорошо. Кнокер будет отвечать своими словами. Передумаешь — /knockerai install"
                                                            ),
                                                        false
                                                    );
                                                return 1;
                                            }
                                        )
                                ))
                            .then(CommandManager.literal("status").executes(context -> {
                                ((ServerCommandSource)context.getSource()).sendFeedback(() -> Text.literal("§7" + KnockerAISetup.status()), false);
                                return 1;
                            }))
                    );
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("knockerbug")
                                .executes(context -> bugReport((ServerCommandSource)context.getSource(), "")))
                            .then(
                                CommandManager.argument("text", StringArgumentType.greedyString())
                                    .executes(context -> bugReport((ServerCommandSource)context.getSource(), StringArgumentType.getString(context, "text")))
                            )
                    );
                    dispatcher.register(
                        (LiteralArgumentBuilder)((LiteralArgumentBuilder)CommandManager.literal("knockerreload").requires(src -> src.hasPermissionLevel(2)))
                            .executes(
                                context -> {
                                    KnockerConfig.load();
                                    ((ServerCommandSource)context.getSource())
                                        .sendFeedback(
                                            () -> Text.literal(
                                                    KnockerConfig.useExternalAI()
                                                        ? "§aКонфиг перечитан: отвечает внешний ИИ"
                                                        : "§aКонфиг перечитан: Кнокер отвечает сам"
                                                ),
                                            false
                                        );
                                    return 1;
                                }
                            )
                    );
                }
            );
    }

    private static int bugReport(ServerCommandSource src, String text) {
        ServerPlayerEntity player = src.getPlayer();
        if (player == null) {
            return 0;
        } else {
            try {
                Path file = KnockerBugReport.create(player, text);
                String path = file.toAbsolutePath().toString();
                src.sendFeedback(
                    () -> Text.literal("§aБаг-репорт сохранён. Скинь этот файл нам в телеграм (t.me/vesperlorngame):")
                            .append(
                                Text.literal("\n§7" + path)
                                    .styled(
                                        s -> s.withClickEvent(new ClickEvent(Action.COPY_TO_CLIPBOARD, path))
                                                .withHoverEvent(new HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, Text.literal("Нажми — путь скопируется")))
                                    )
                            ),
                    false
                );
                return 1;
            } catch (Exception var5) {
                LOGGER.error("Не удалось создать баг-репорт", var5);
                src.sendError(Text.literal("Не удалось создать баг-репорт: " + var5.getMessage()));
                return 0;
            }
        }
    }

    private static void tickSpawnChecks(MinecraftServer server) {
        long now = (long)server.getTicks();
        if (now % 600L == 0L) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (!player.isSpectator() && !pendingSpawnChecks.containsKey(player.getUuid()) && !player.getCommandTags().contains("aiknocker_gone")) {
                    if (findKnocker(player) != null) {
                        missingChecks.remove(player.getUuid());
                    } else if (isHisPlayer(player) && missingChecks.merge(player.getUuid(), 1, Integer::sum) >= 2) {
                        missingChecks.remove(player.getUuid());
                        Long at = respawnAt.get(player.getUuid());
                        if (at == null && player.getCommandTags().contains("aiknocker_dead")) {
                            respawnAt.put(player.getUuid(), now + 1200L);
                        } else if (at == null || now >= at) {
                            respawnAt.remove(player.getUuid());
                            boolean wasDead = player.getCommandTags().remove("aiknocker_dead");
                            KnockerEntity k = spawnFar(player, loadPoints(player));
                            if (wasDead) {
                                k.rememberEvent("я вернулся. она думала, что убила меня");
                            }

                            LOGGER.info("Кнокер появился вдалеке от {}", player.getName().getString());
                        }
                    }
                }
            }
        }

        if (!pendingSpawnChecks.isEmpty()) {
            Iterator<Entry<UUID, Integer>> it = pendingSpawnChecks.entrySet().iterator();

            while (it.hasNext()) {
                Entry<UUID, Integer> entry = it.next();
                int left = entry.getValue() - 1;
                if (left > 0) {
                    entry.setValue(left);
                } else {
                    it.remove();
                    ServerPlayerEntity playerx = server.getPlayerManager().getPlayer(entry.getKey());
                    if (playerx != null) {
                        KnockerAISetup.onJoin(playerx);
                        if (!playerx.getCommandTags().contains("aiknocker_gone")) {
                            KnockerEntity knocker = findKnocker(playerx);
                            if (knocker == null) {
                                if (isHisPlayer(playerx)) {
                                    if (playerx.getCommandTags().contains("aiknocker_dead")) {
                                        respawnAt.putIfAbsent(playerx.getUuid(), (long)server.getTicks() + 1200L);
                                    } else {
                                        spawnFar(playerx, loadPoints(playerx));
                                        LOGGER.info("Кнокер появился вдалеке от {}", playerx.getName().getString());
                                    }
                                }
                            } else {
                                knocker.getObserver().onPlayerReturned(playerx);
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean isHisPlayer(ServerPlayerEntity player) {
        UUID chosen = KnockerMemoryStore.worldChosen();
        return chosen == null || chosen.equals(player.getUuid());
    }

    public static KnockerEntity findKnocker(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        KnockerEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (KnockerEntity k : world.getEntitiesByType(KNOCKER, kx -> kx.isAlive())) {
            double d = k.squaredDistanceTo(player);
            if (d < bestDist) {
                bestDist = d;
                best = k;
            }
        }

        return best;
    }

    public static void savePoints(ServerPlayerEntity player, int points) {
        String tag = "aiknocker_pts_" + points;
        if (!player.getCommandTags().contains(tag)) {
            player.getCommandTags().removeIf(t -> t.startsWith("aiknocker_pts_"));
            player.addCommandTag(tag);
        }
    }

    public static int loadPoints(ServerPlayerEntity player) {
        for (String t : player.getCommandTags()) {
            if (t.startsWith("aiknocker_pts_")) {
                try {
                    return Integer.parseInt(t.substring("aiknocker_pts_".length()));
                } catch (NumberFormatException var4) {
                }
            }
        }

        return 0;
    }

    public static void scheduleReturn(ServerPlayerEntity player, int points, int delay) {
        savePoints(player, points);
        player.addCommandTag("aiknocker_dead");
        MinecraftServer server = player.getServer();
        if (server != null) {
            respawnAt.put(player.getUuid(), (long)server.getTicks() + (long)delay);
        }
    }

    private static void welcome(ServerPlayerEntity player) {
        if (!"done".equals(KnockerConfig.welcome)) {
            KnockerConfig.save("welcome", "done");
            KnockerConfig.welcome = "done";
            player.sendMessage(Text.literal("§5§lAI Knocker §r§7от команды §dVesperLorn"), false);
            player.sendMessage(
                Text.literal("§7Новости, обновления и баги — в нашем телеграме: ")
                    .append(
                        Text.literal("§d§nt.me/vesperlorngame")
                            .styled(
                                st -> st.withClickEvent(new ClickEvent(Action.OPEN_URL, "https://t.me/vesperlorngame"))
                                        .withHoverEvent(new HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, Text.literal("открыть канал")))
                            )
                    ),
                false
            );
        }
    }

    public static KnockerEntity spawnFar(ServerPlayerEntity player, int points) {
        ServerWorld world = player.getServerWorld();
        Vec3d best = findHideSpot(player, 18.0, 32.0, false);
        KnockerEntity knocker;
        if (best == null) {
            knocker = spawnNear(player, 6.0);
        } else {
            knocker = new KnockerEntity(KNOCKER, world);
            knocker.refreshPositionAndAngles(best.x, best.y, best.z, 0.0F, 0.0F);
            world.spawnEntity(knocker);
        }

        knocker.setObsessionPoints(points);
        knocker.choose(player);
        if (best != null && lastSpotIsTree) {
            knocker.startPeeking(player, 1200 + world.getRandom().nextInt(1200));
        }

        return knocker;
    }

    public static Vec3d findHideSpot(ServerPlayerEntity player, double minDist, double maxDist, boolean inView) {
        ServerWorld world = player.getServerWorld();
        lastSpotIsTree = false;
        Random rnd = world.getRandom();
        Vec3d best = null;
        double lookAngle = Math.toRadians((double)(player.getYaw() + 90.0F));

        for (int attempt = 0; attempt < 60 && best == null; attempt++) {
            double angle = inView ? lookAngle + (rnd.nextDouble() - 0.5) * Math.toRadians(100.0) : rnd.nextDouble() * Math.PI * 2.0;
            double dist = minDist + rnd.nextDouble() * (maxDist - minDist);
            int x = (int)Math.floor(player.getX() + Math.cos(angle) * dist);
            int z = (int)Math.floor(player.getZ() + Math.sin(angle) * dist);
            int y = world.getTopY(Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos ground = new BlockPos(x, y, z);
            BlockPos trunk = null;
            Iterator dx = BlockPos.iterate(ground.add(-3, -1, -3), ground.add(3, 2, 3)).iterator();

            while (true) {
                if (dx.hasNext()) {
                    BlockPos p = (BlockPos)dx.next();
                    if (!world.getBlockState(p).isIn(BlockTags.LOGS)) {
                        continue;
                    }

                    trunk = p.toImmutable();
                }

                if (trunk != null) {
                    double dxx = (double)trunk.getX() + 0.5 - player.getX();
                    double dz = (double)trunk.getZ() + 0.5 - player.getZ();
                    Direction away = Direction.getFacing(dxx, 0.0, dz);
                    int sx = trunk.getX() + away.getOffsetX();
                    int sz = trunk.getZ() + away.getOffsetZ();
                    int sy = world.getTopY(Type.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                    if (Math.abs((double)sy - player.getY()) < 12.0
                        && world.isSpaceEmpty(KNOCKER.getDimensions().getBoxAt((double)sx + 0.5, (double)sy, (double)sz + 0.5))) {
                        best = new Vec3d((double)sx + 0.5, (double)sy, (double)sz + 0.5);
                        lastSpotIsTree = true;
                    }
                }

                if (best == null
                    && attempt >= 40
                    && Math.abs((double)y - player.getY()) < 12.0
                    && world.isSpaceEmpty(KNOCKER.getDimensions().getBoxAt((double)x + 0.5, (double)y, (double)z + 0.5))) {
                    best = new Vec3d((double)x + 0.5, (double)y, (double)z + 0.5);
                }
                break;
            }
        }

        return best;
    }

    private static KnockerEntity spawnNear(ServerPlayerEntity player, double dist) {
        ServerWorld world = player.getServerWorld();
        KnockerEntity knocker = new KnockerEntity(KNOCKER, world);
        double[][] offsets = new double[][]{{dist, dist}, {-dist, dist}, {dist, -dist}, {-dist, -dist}, {0.0, 0.0}};

        for (double[] o : offsets) {
            double x = player.getX() + o[0];
            double z = player.getZ() + o[1];
            if (o[0] == 0.0 && o[1] == 0.0 || world.isSpaceEmpty(KNOCKER.getDimensions().getBoxAt(x, player.getY(), z))) {
                knocker.refreshPositionAndAngles(x, player.getY(), z, player.getYaw() + 180.0F, 0.0F);
                break;
            }
        }

        world.spawnEntity(knocker);
        return knocker;
    }
}
