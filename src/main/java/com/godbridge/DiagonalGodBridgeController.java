package com.godbridge;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

/**
 * Independent diagonal bridge controller. The bridge path is rasterized into
 * alternating cardinal block placements while the player travels on a 45 degree line.
 */
final class DiagonalGodBridgeController {
    private static final double MAX_LINE_ERROR = 0.38D;
    private static final double MIN_PROGRESS = 0.002D;
    private static final int MOVEMENT_GRACE_TICKS = 12;
    private static final int JUMP_INTERVAL = 8;
    private static final int VERIFY_TICKS = 20;

    private final GodBridgeController normal;
    final GodBridgePlacement placement = new GodBridgePlacement();
    private final GodBridgeClickScheduler clicks = new GodBridgeClickScheduler();
    private final GodBridgeJumpController jumps = new GodBridgeJumpController();
    private final Map<BlockPos, Integer> pending = new HashMap<BlockPos, Integer>();

    boolean enabled;
    int placed;
    private World world;
    private BlockPos head;
    private int signX, signZ;
    private boolean nextX;
    private float diagonalYaw;
    private double originX, originZ;
    private double lateralOffset;
    private int movementTicks;

    DiagonalGodBridgeController(GodBridgeController normal) {
        this.normal = normal;
    }

    void toggle() {
        if (enabled) {
            stop("Diagonal Godbridge: OFF");
        } else {
            start();
        }
    }

    private void start() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld == null || p.capabilities.isFlying || p.isSpectator()
                || p.isRiding() || !p.onGround || normal.enabled || normal.isBraking()) {
            GodBridgeController.say("Diagonal Godbridge: cannot start in current state");
            return;
        }
        if (!GodBridgePlacement.selectBlock(p, false)) {
            GodBridgeController.say("Diagonal Godbridge: hold a full solid block");
            return;
        }
        head = new BlockPos(p.posX, p.posY - 0.5D, p.posZ);
        if (GodBridgePlacement.replaceable(mc.theWorld, head)) {
            GodBridgeController.say("Diagonal Godbridge: stand on a solid block");
            return;
        }

        // Backward travel follows the nearest 45-degree yaw (45/135/225/315).
        diagonalYaw = Math.round((p.rotationYaw - 45.0F) / 90.0F) * 90.0F + 45.0F;
        double radians = Math.toRadians(diagonalYaw);
        double vx = (float) Math.sin(radians);
        double vz = (float) -Math.cos(radians);
        signX = vx >= 0 ? 1 : -1;
        signZ = vz >= 0 ? 1 : -1;
        nextX = true;
        originX = p.posX;
        originZ = p.posZ;
        p.rotationYaw = diagonalYaw;
        world = mc.theWorld;
        pending.clear();
        clicks.reset();
        jumps.reset();
        placed = 0;
        movementTicks = 0;
        enabled = true;
        GodBridgeController.say("Diagonal Godbridge: ON");
    }

    void stop(String reason) {
        if (!enabled) return;
        enabled = false;
        pending.clear();
        GodBridgeMovement.release();
        GodBridgeController.say(reason);
    }

    void tick() {
        if (!enabled) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld != world || p.isDead || p.getHealth() <= 0
                || mc.currentScreen != null || !mc.inGameHasFocus || p.isSpectator()
                || p.isRiding() || p.isInWater() || p.isInLava() || p.isOnLadder()
                || p.capabilities.isFlying) {
            stop("Diagonal Godbridge: paused (invalid player state)");
            return;
        }
        if (!GodBridgePlacement.selectBlock(p, false)) {
            stop("Diagonal Godbridge: paused (out of blocks)");
            return;
        }
        if (p.movementInput != null && p.movementInput.moveForward > 0.1F) {
            stop("Diagonal Godbridge: paused (not moving backward)");
            return;
        }

        double dx = p.posX - originX;
        double dz = p.posZ - originZ;
        double lateral = (dx * signZ - dz * signX) * 0.7071067811865476D;
        lateralOffset = lateral;
        double progress = (dx * signX + dz * signZ) * 0.7071067811865476D;
        if (Math.abs(lateral) > MAX_LINE_ERROR) {
            stop("Diagonal Godbridge: paused (left diagonal line)");
            return;
        }
        if (progress < -0.25D || p.posY < head.getY() + 0.35D) {
            stop("Diagonal Godbridge: paused (unsafe position)");
            return;
        }
        if (p.motionX * signX + p.motionZ * signZ < -0.01D) {
            stop("Diagonal Godbridge: paused (wrong movement direction)");
            return;
        }
        if (Math.abs(p.motionX) + Math.abs(p.motionZ) < MIN_PROGRESS) {
            if (++movementTicks > MOVEMENT_GRACE_TICKS) {
                stop("Diagonal Godbridge: paused (movement stopped)");
                return;
            }
        } else {
            movementTicks = 0;
        }
        if (rejected()) {
            stop("Diagonal Godbridge: paused (server rejected placement)");
            return;
        }

        drive(mc, p);
    }

    private boolean rejected() {
        Iterator<Map.Entry<BlockPos, Integer>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Integer> entry = it.next();
            if (GodBridgePlacement.replaceable(world, entry.getKey())) return true;
            entry.setValue(entry.getValue() - 1);
            if (entry.getValue() <= 0) it.remove();
        }
        return false;
    }

    private void drive(Minecraft mc, EntityPlayerSP p) {
        EnumFacing step = nextX ? (signX > 0 ? EnumFacing.EAST : EnumFacing.WEST)
                : (signZ > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH);
        float aimYaw = GodBridgeRotation.stanceYaw(step.getHorizontalIndex() * 90.0F, true);
        float pitch = 75.0F;
        MovingObjectPosition hit = placement.trace(mc, aimYaw, pitch, head, step);

        if (hit == null) {
            // Keep the player's view free; only movement keys are controlled.
            applyMovement(p);
            return;
        }

        if (clicks.tick(6, 30) && placement.click(mc, hit)) {
            BlockPos target = head.offset(step);
            if (!GodBridgePlacement.replaceable(world, target)) {
                clicks.consume();
                head = target;
                nextX = !nextX;
                placed++;
                pending.put(target, VERIFY_TICKS);
                jumps.onPlaced(JUMP_INTERVAL);
            }
        }
        // A true 45-degree backward vector is produced by the snapped diagonal yaw.
        // No sneak and no forced camera rotation are used.
        applyMovement(p);
    }

    private void applyMovement(EntityPlayerSP p) {
        boolean left = Math.abs(lateralOffset) > 0.08D && lateralOffset > 0.0D;
        boolean right = Math.abs(lateralOffset) > 0.08D && lateralOffset < 0.0D;
        GodBridgeMovement.apply(true, false, left, right, false, jumps.shouldJump(p.onGround));
    }
}
