package com.eyreland.shield.capture

import com.comphenix.protocol.ProtocolLibrary
import com.eyreland.shield.config.CaptureConfig
import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.Server
import org.bukkit.block.Block
import org.bukkit.entity.Boat
import org.bukkit.entity.Entity
import org.bukkit.entity.HappyGhast
import org.bukkit.entity.Minecart
import org.bukkit.entity.Player
import org.bukkit.entity.Shulker
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityPotionEffectEvent
import org.bukkit.event.entity.EntityToggleGlideEvent
import org.bukkit.event.entity.EntityToggleSwimEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.event.player.PlayerVelocityEvent
import org.bukkit.event.vehicle.VehicleEnterEvent
import org.bukkit.event.vehicle.VehicleExitEvent
import org.bukkit.plugin.Plugin
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 采集 Paper 已经解释过的权威事实。监听器只构造稳定标量并非阻塞入队，
 * 不做特征工程、裁决或任何玩家处置。
 */
class AuthorityCaptureService(
    private val plugin: Plugin,
    private val config: CaptureConfig,
    private val capture: PacketCaptureService,
) : Listener {
    private val heartbeatTasks = ConcurrentHashMap<UUID, ScheduledTask>()
    private val environmentTasks = ConcurrentHashMap<UUID, ScheduledTask>()
    private val environments = ConcurrentHashMap<UUID, Map<String, Any?>>()

    fun start() {
        plugin.server.pluginManager.registerEvents(this, plugin)
        plugin.server.onlinePlayers.forEach(::scheduleHeartbeat)
        plugin.server.onlinePlayers.forEach(::scheduleEnvironment)
    }

    fun stop() {
        HandlerList.unregisterAll(this)
        heartbeatTasks.values.forEach(ScheduledTask::cancel)
        heartbeatTasks.clear()
        environmentTasks.values.forEach(ScheduledTask::cancel)
        environmentTasks.clear()
        environments.clear()
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        scheduleHeartbeat(event.player)
        scheduleEnvironment(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        heartbeatTasks.remove(event.player.uniqueId)?.cancel()
        environmentTasks.remove(event.player.uniqueId)?.cancel()
        environments.remove(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onClientAttack(event: PrePlayerAttackEntityEvent) {
        val target = event.attacked
        emit(
            player = event.player,
            source = "server_event",
            eventType = "attack_intent",
            category = CaptureCategory.COMBAT,
            action = "ATTACK",
            target = target,
            payload = linkedMapOf(
                "will_attack" to event.willAttack(),
                "cancelled" to event.isCancelled,
                "item" to event.player.inventory.itemInMainHand.type.name,
                "eye" to locationMap(event.player.eyeLocation),
                "target_box" to boxMap(target.boundingBox),
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onBlockDamage(event: BlockDamageEvent) {
        val block = event.block
        emit(
            player = event.player,
            source = "server_event",
            eventType = "block_damage",
            category = CaptureCategory.INTERACTION,
            action = "DAMAGE",
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "block" to blockMap(block),
                "material" to block.type.name,
                "item" to event.itemInHand.type.name,
                "insta_break" to event.instaBreak,
                "break_speed" to block.getBreakSpeed(event.player),
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onBlockBreak(event: BlockBreakEvent) {
        val block = event.block
        emit(
            player = event.player,
            source = "server_event",
            eventType = "block_break",
            category = CaptureCategory.INTERACTION,
            action = "BREAK",
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "block" to blockMap(block),
                "material" to block.type.name,
                "item" to event.player.inventory.itemInMainHand.type.name,
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onBlockPlace(event: BlockPlaceEvent) {
        emit(
            player = event.player,
            source = "server_event",
            eventType = "block_place",
            category = CaptureCategory.INTERACTION,
            action = "PLACE",
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "block" to blockMap(event.blockPlaced),
                "material" to event.blockPlaced.type.name,
                "against" to blockMap(event.blockAgainst),
                "hand" to event.hand.name,
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onAttackDamage(event: EntityDamageByEntityEvent) {
        val attacker = event.damager as? Player ?: return
        emit(
            player = attacker,
            source = "server_event",
            eventType = "attack_result",
            category = CaptureCategory.COMBAT,
            action = "DAMAGE",
            target = event.entity,
            payload = linkedMapOf(
                "accepted" to (!event.isCancelled && event.finalDamage > 0.0),
                "cancelled" to event.isCancelled,
                "damage" to event.damage,
                "final_damage" to event.finalDamage,
                "critical" to event.isCritical,
                "cause" to event.cause.name,
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onAttackKnockback(event: EntityPushedByEntityAttackEvent) {
        val attacker = event.pushedBy as? Player ?: return
        emit(
            player = attacker,
            source = "server_event",
            eventType = "attack_knockback",
            category = CaptureCategory.COMBAT,
            action = "KNOCKBACK",
            target = event.entity,
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "cause" to event.cause.name,
                "final_knockback" to vectorMap(event.knockback),
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onTeleport(event: PlayerTeleportEvent) {
        val correctionCandidate = event.cause == PlayerTeleportEvent.TeleportCause.UNKNOWN
        emit(
            player = event.player,
            source = "server_event",
            eventType = if (correctionCandidate) "position_correction" else "teleport",
            category = CaptureCategory.PLAYER_STATE,
            action = event.cause.name,
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "correction_candidate" to correctionCandidate,
                "cause" to event.cause.name,
                "from" to locationMap(event.from),
                "to" to locationMap(event.to),
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onVelocity(event: PlayerVelocityEvent) {
        emit(
            player = event.player,
            source = "server_event",
            eventType = "velocity",
            category = CaptureCategory.PLAYER_STATE,
            action = "SET_VELOCITY",
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "velocity" to vectorMap(event.velocity),
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEffect(event: EntityPotionEffectEvent) {
        val player = event.entity as? Player ?: return
        val effect = event.newEffect ?: event.oldEffect
        emit(
            player = player,
            source = "server_event",
            eventType = "effect_change",
            category = CaptureCategory.PLAYER_STATE,
            action = event.action.name,
            payload = linkedMapOf(
                "cancelled" to event.isCancelled,
                "cause" to event.cause.name,
                "override" to event.isOverride,
                "effect" to effect?.let {
                    linkedMapOf(
                        "type" to it.type.key.toString(),
                        "amplifier" to it.amplifier,
                        "duration_ticks" to it.duration,
                        "ambient" to it.isAmbient,
                    )
                },
            ),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onFlight(event: PlayerToggleFlightEvent) = emitToggle(
        event.player,
        "flight_change",
        event.isFlying,
        event.isCancelled,
    )

    @EventHandler(priority = EventPriority.MONITOR)
    fun onGlide(event: EntityToggleGlideEvent) {
        val player = event.entity as? Player ?: return
        emitToggle(player, "glide_change", event.isGliding, event.isCancelled)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onSwim(event: EntityToggleSwimEvent) {
        val player = event.entity as? Player ?: return
        emitToggle(player, "swim_change", event.isSwimming, event.isCancelled)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onVehicleEnter(event: VehicleEnterEvent) {
        val player = event.entered as? Player ?: return
        emit(
            player,
            "server_event",
            "vehicle_change",
            CaptureCategory.VEHICLE,
            "ENTER",
            event.vehicle,
            linkedMapOf("enabled" to !event.isCancelled, "cancelled" to event.isCancelled),
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onVehicleExit(event: VehicleExitEvent) {
        val player = event.exited as? Player ?: return
        emit(
            player,
            "server_event",
            "vehicle_change",
            CaptureCategory.VEHICLE,
            "EXIT",
            event.vehicle,
            linkedMapOf("enabled" to false, "cancelled" to event.isCancelled),
        )
    }

    private fun scheduleEnvironment(player: Player) {
        val uuid = player.uniqueId
        if (environmentTasks.containsKey(uuid)) return
        val task = player.scheduler.runAtFixedRate(
            plugin,
            { emitEnvironmentChange(player) },
            { environmentTasks.remove(uuid) },
            1L,
            1L,
        )
        if (task != null) environmentTasks[uuid] = task
    }

    /** 每刻比对，只在影响移动的环境变化时上报，补足心跳之间的空白。 */
    private fun emitEnvironmentChange(player: Player) {
        if (!player.isOnline) return
        val feet = player.location.block.type
        val eye = player.eyeLocation.block.type
        val environment = linkedMapOf<String, Any?>(
            "in_water" to player.isInWater,
            "under_water" to player.isUnderWater,
            "in_lava" to player.isInLava,
            "in_powder_snow" to player.isInPowderedSnow,
            "in_cobweb" to (feet == Material.COBWEB || eye == Material.COBWEB),
            "in_bubble_column" to (feet == Material.BUBBLE_COLUMN),
            "climbing" to player.isClimbing,
            "gliding" to player.isGliding,
            "swimming" to player.isSwimming,
            "flying" to player.isFlying,
            "riptiding" to player.isRiptiding,
            "inside_vehicle" to player.isInsideVehicle,
            "unsupported_ground" to unsupportedGround(player),
        )
        if (environments.put(player.uniqueId, environment) == environment) return
        emit(
            player = player,
            source = "server_event",
            eventType = "environment_change",
            category = CaptureCategory.PLAYER_STATE,
            action = "CHANGE",
            payload = environment,
        )
    }

    /** 服务端脚下没有支撑、客户端却报着地或离地停在流体面上方时返回脚下方块，否则为 null。 */
    private fun unsupportedGround(player: Player): String? {
        if (player.isInsideVehicle || player.isFlying || player.isGliding) return null
        if (!(player as Entity).isOnGround) {
            // 原版落进或跳出流体只在液面附近停一两刻。
            val fluid = player.location.subtract(0.0, SKIM_DEPTH, 0.0).block
            return if (fluid.isLiquid && !player.isInWater && !player.isInLava) fluid.type.key.key else null
        }
        val below = player.location.subtract(0.0, SUPPORT_DEPTH, 0.0).block
        val box = player.boundingBox
        val underfoot = BoundingBox(box.minX, box.minY - SUPPORT_DEPTH, box.minZ, box.maxX, box.minY, box.maxZ)
        if (player.wouldCollideUsing(underfoot)) return null
        // 服务端只在快乐恶魂静止时算它的碰撞，船与矿车的位置也和客户端错开几刻。
        val standable = player.world.getNearbyEntities(underfoot.clone().expand(ENTITY_MARGIN, ENTITY_DEPTH, ENTITY_MARGIN)) {
            it is HappyGhast || it is Boat || it is Minecart || it is Shulker
        }
        return if (standable.isEmpty()) below.type.key.key else null
    }

    private fun scheduleHeartbeat(player: Player) {
        val uuid = player.uniqueId
        if (heartbeatTasks.containsKey(uuid)) return
        val tps = MinuteTps()
        val task = player.scheduler.runAtFixedRate(
            plugin,
            { emitHeartbeat(player, tps) },
            { heartbeatTasks.remove(uuid) },
            1L,
            config.heartbeatIntervalTicks,
        )
        if (task != null) heartbeatTasks[uuid] = task
    }

    /**
     * Folia 的 getTPS 每次调用都生成 1、5、15 分钟三份 tick 报告并各自排序，
     * 一分钟均值按 [TPS_REFRESH_NANOS] 复用。只在所属玩家的调度任务里读写。
     */
    private class MinuteTps {
        private var value = 0.0
        private var refreshAt = System.nanoTime()

        fun read(server: Server): Double {
            val now = System.nanoTime()
            if (now - refreshAt >= 0) {
                value = server.tps.firstOrNull() ?: 0.0
                refreshAt = now + TPS_REFRESH_NANOS
            }
            return value
        }
    }

    private fun emitHeartbeat(player: Player, tps: MinuteTps) {
        if (!player.isOnline) return
        val location = player.location
        val server = plugin.server
        val effects = player.activePotionEffects
            .sortedBy { it.type.key.toString() }
            .map {
                linkedMapOf(
                    "type" to it.type.key.toString(),
                    "amplifier" to it.amplifier,
                    "duration_ticks" to it.duration,
                    "ambient" to it.isAmbient,
                )
            }
        val payload = linkedMapOf<String, Any?>(
            "position" to locationMap(location),
            "velocity" to vectorMap(player.velocity),
            "state" to linkedMapOf(
                "on_ground" to (player as Entity).isOnGround,
                "allow_flight" to player.allowFlight,
                "flying" to player.isFlying,
                "gliding" to player.isGliding,
                "swimming" to player.isSwimming,
                "climbing" to player.isClimbing,
                "riptiding" to player.isRiptiding,
                "inside_vehicle" to player.isInsideVehicle,
                "vehicle_type" to player.vehicle?.type?.name,
            ),
            "environment" to linkedMapOf(
                "in_water" to player.isInWater,
                "under_water" to player.isUnderWater,
                "in_lava" to player.isInLava,
                "in_powder_snow" to player.isInPowderedSnow,
                "collides_at_position" to player.collidesAt(location),
            ),
            "network" to linkedMapOf("ping_ms" to player.ping),
            "server" to linkedMapOf(
                "server_tick" to server.currentTick,
                "tps_1m" to tps.read(server),
                "mspt" to server.averageTickTime.coerceAtLeast(0.0),
            ),
            "attributes" to linkedMapOf(
                "movement_speed" to player.attribute("movement_speed"),
                "flying_speed" to player.attribute("flying_speed"),
                "attack_speed" to player.attribute("attack_speed"),
                "jump_strength" to player.attribute("jump_strength"),
                "gravity" to player.attribute("gravity"),
            ),
            "effects" to effects,
        )
        emit(
            player = player,
            source = "server_heartbeat",
            eventType = "player_heartbeat",
            category = CaptureCategory.PLAYER_STATE,
            action = "SNAPSHOT",
            payload = payload,
        )
    }

    private fun Player.attribute(key: String): Double? = listOf(key, "generic.$key")
        .firstNotNullOfOrNull { candidate ->
            Registry.ATTRIBUTE.get(NamespacedKey.minecraft(candidate))
                ?.let { getAttribute(it)?.value }
        }

    private fun emitToggle(
        player: Player,
        eventType: String,
        enabled: Boolean,
        cancelled: Boolean,
    ) {
        emit(
            player = player,
            source = "server_event",
            eventType = eventType,
            category = CaptureCategory.PLAYER_STATE,
            action = if (enabled) "ENABLE" else "DISABLE",
            payload = linkedMapOf("enabled" to enabled, "cancelled" to cancelled),
        )
    }

    private fun emit(
        player: Player,
        source: String,
        eventType: String,
        category: CaptureCategory,
        action: String? = null,
        target: Entity? = null,
        payload: Map<String, Any?> = emptyMap(),
    ) {
        capture.emitSemantic(
            playerUuid = player.uniqueId,
            source = source,
            eventType = eventType,
            category = category,
            action = action,
            targetEntityId = target?.entityId,
            targetEntityUuid = target?.uniqueId,
            targetEntityType = target?.type?.name,
            observedProtocol = protocolVersion(player),
            payload = payload,
        )
    }

    private fun protocolVersion(player: Player): Int? = runCatching {
        ProtocolLibrary.getProtocolManager().getProtocolVersion(player)
    }.getOrNull()?.takeIf { it >= 0 }

    private fun vectorMap(vector: Vector): Map<String, Double> = linkedMapOf(
        "x" to vector.x,
        "y" to vector.y,
        "z" to vector.z,
    )

    private fun blockMap(block: Block): Map<String, Int> = linkedMapOf(
        "x" to block.x,
        "y" to block.y,
        "z" to block.z,
    )

    private fun boxMap(box: BoundingBox): Map<String, Double> = linkedMapOf(
        "min_x" to box.minX,
        "min_y" to box.minY,
        "min_z" to box.minZ,
        "max_x" to box.maxX,
        "max_y" to box.maxY,
        "max_z" to box.maxZ,
    )

    private fun locationMap(location: Location): Map<String, Any?> = linkedMapOf(
        "world" to location.world?.name,
        "x" to location.x,
        "y" to location.y,
        "z" to location.z,
        "yaw" to location.yaw,
        "pitch" to location.pitch,
    )

    private companion object {
        const val SUPPORT_DEPTH = 0.03
        const val SKIM_DEPTH = 0.2
        const val ENTITY_MARGIN = 1.0
        const val ENTITY_DEPTH = 0.5
        const val TPS_REFRESH_NANOS = 30_000_000_000L
    }
}
