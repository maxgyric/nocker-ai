package com.theneru.knocker.entity;

import com.theneru.knocker.ModSounds;
import com.theneru.knocker.util.KnockerMessages;
import com.theneru.knocker.util.KnockerPhase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.attribute.EntityAttributes;

public class KnockerGuard {
    private final KnockerEntity knocker;
    private final KnockerMovement movement;
    private LivingEntity enemy = null;
    private int enemyTimer = 0;
    private int killLineCooldown = 0;
    private KnockerPhase lastPhase = null;
    private int stuckTicks = 0;
    private final Map<UUID, Integer> unreachable = new HashMap<>();
    private boolean revenge = false;
    private boolean askedForHelp = false;

    public KnockerGuard(KnockerEntity knocker, KnockerMovement movement) {
        this.knocker = knocker;
        this.movement = movement;
    }

    public void revenge(LivingEntity killer) {
        this.enemy = killer;
        this.enemyTimer = 1200;
        this.revenge = true;
        this.askedForHelp = false;
        this.knocker.setTarget(killer);
        this.movement.teleportTo(killer.getPos().add(1.0, 0.0, 0.0));
    }

    public boolean isFighting() {
        return this.enemy != null && this.enemy.isAlive();
    }

    public void tick(PlayerEntity player) {
        KnockerPhase phase = this.knocker.getPhase();
        this.updateStats(phase);
        if (this.killLineCooldown > 0) {
            this.killLineCooldown--;
        }

        if (this.enemy != null) {
            if (!this.enemy.isAlive()) {
                this.onKilled(player, phase);
                this.stop();
            } else if (--this.enemyTimer <= 0 || !this.revenge && this.enemy.squaredDistanceTo(player) > 1600.0) {
                this.giveUp();
            }
        }

        if (this.enemy == null && this.knocker.tickCounter % 10 == 0) {
            LivingEntity found = null;
            if (phase.ordinal() >= KnockerPhase.OBSESSION.ordinal()) {
                found = this.attackerOf(player);
            }

            if (found == null && phase == KnockerPhase.PARANOIA) {
                found = this.nearest(player, 10.0, e -> isThreat(e, player) && !isPet(e));
            }

            if (found != null) {
                this.engage(player, found);
            }
        }

        if (this.enemy != null) {
            this.knocker.setTarget(this.enemy);
            double d = this.knocker.squaredDistanceTo(this.enemy);
            if (d > 144.0) {
                if (this.revenge) {
                    this.movement.teleportTo(this.enemy.getPos().add(1.0, 0.0, 0.0));
                } else {
                    this.jumpTo(this.enemy, player);
                }
            }

            if (d > 12.25) {
                this.stuckTicks++;
            } else {
                this.stuckTicks = 0;
            }

            if (this.stuckTicks == 60) {
                this.jumpTo(this.enemy, player);
            }

            if (this.stuckTicks > 140) {
                this.giveUp();
            }
        }

        if (this.knocker.tickCounter % 200 == 0) {
            this.unreachable.values().removeIf(t -> t < this.knocker.tickCounter);
        }
    }

    public boolean help(PlayerEntity player) {
        LivingEntity target = this.attackerOf(player);
        if (target == null) {
            target = this.nearest(player, 16.0, e -> e instanceof Monster);
        }

        if (target == null) {
            this.movement.teleportBehind(player);
            return false;
        } else {
            this.engage(player, target);
            this.askedForHelp = true;
            this.jumpTo(target, player);
            return true;
        }
    }

    private void engage(PlayerEntity player, LivingEntity target) {
        this.askedForHelp = false;
        this.enemy = target;
        this.enemyTimer = 600;
        this.knocker.setTarget(target);
    }

    private void stop() {
        this.revenge = false;
        this.enemy = null;
        this.stuckTicks = 0;
        this.knocker.setTarget(null);
        this.knocker.getNavigation().stop();
    }

    private void giveUp() {
        if (this.enemy != null) {
            this.unreachable.put(this.enemy.getUuid(), this.knocker.tickCounter + 1200);
        }

        this.stop();
    }

    private static boolean isThreat(LivingEntity e, PlayerEntity player) {
        if (e instanceof Monster) {
            return true;
        } else {
            if (e instanceof MobEntity mob && mob.getTarget() == player) {
                return true;
            }

            return false;
        }
    }

    private void onKilled(PlayerEntity player, KnockerPhase phase) {
        if (this.revenge) {
            this.knocker.rememberEvent("я убил того, кто убил её");
            this.knocker.getChat().say(player, phase == KnockerPhase.PARANOIA ? "ОН МЁРТВ. ОН БОЛЬШЕ НИКОГДА." : "Он больше никого не тронет.");
        } else {
            if (this.askedForHelp) {
                this.askedForHelp = false;
                this.knocker.addObsession(5);
                this.knocker.rememberEvent("она попросила о помощи, и я убил того, кто ей угрожал");
            }

            String line = KnockerMessages.killLine(phase);
            if (line != null && this.killLineCooldown <= 0 && this.knocker.getRandom().nextInt(10) < 4) {
                this.killLineCooldown = 3600;
                this.knocker.getChat().say(player, line);
                if (phase == KnockerPhase.PARANOIA && this.knocker.getRandom().nextInt(2) == 0) {
                    this.knocker.playSoundFor(player, ModSounds.LAUGH_DISTORTED, 0.6F, 1.0F);
                }
            }
        }
    }

    private void jumpTo(LivingEntity target, PlayerEntity player) {
        Vec3d toPlayer = player.getPos().subtract(target.getPos());
        Vec3d dir = toPlayer.lengthSquared() > 0.01 ? toPlayer.normalize() : new Vec3d(1.0, 0.0, 0.0);
        this.movement.teleportTo(target.getPos().add(dir.multiply(1.5)));
    }

    private LivingEntity attackerOf(PlayerEntity player) {
        LivingEntity attacker = player.getAttacker();
        if (attacker != null && attacker != this.knocker && !(attacker instanceof KnockerEntity) && attacker.isAlive()) {
            if (this.unreachable.containsKey(attacker.getUuid())) {
                return null;
            } else {
                return attacker.squaredDistanceTo(player) > 576.0 ? null : attacker;
            }
        } else {
            return null;
        }
    }

    private LivingEntity nearest(PlayerEntity player, double radius, Predicate<LivingEntity> filter) {
        List<LivingEntity> list = this.knocker
            .getWorld()
            .getEntitiesByClass(
                LivingEntity.class,
                player.getBoundingBox().expand(radius),
                ex -> ex != this.knocker
                        && ex != player
                        && ex.isAlive()
                        && !(ex instanceof KnockerEntity)
                        && !(ex instanceof PlayerEntity)
                        && filter.test(ex)
                        && !this.unreachable.containsKey(ex.getUuid())
                        && !ex.isInvisible()
            );
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (LivingEntity e : list) {
            double d = e.squaredDistanceTo(player);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }

        return best;
    }

    private static boolean isPet(LivingEntity e) {
        if (e instanceof TameableEntity pet && pet.isTamed()) {
            return true;
        }

        return false;
    }

    private void updateStats(KnockerPhase phase) {
        if (phase != this.lastPhase) {
            this.lastPhase = phase;

            double damage = switch (phase) {
                case WATCHER, CURIOUS -> 2.0;
                case ATTACHED -> 6.0;
                case LOVE -> 8.0;
                case OBSESSION -> 14.0;
                case PARANOIA -> 20.0;
            };
            EntityAttributeInstance attack = this.knocker.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            if (attack != null) {
                attack.setBaseValue(damage);
            }
            double maxHealth = switch (phase) {
                case WATCHER, CURIOUS -> 40.0;
                case ATTACHED -> 60.0;
                case LOVE -> 80.0;
                case OBSESSION -> 120.0;
                case PARANOIA -> 200.0;
            };
            EntityAttributeInstance health = this.knocker.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
            if (health != null && health.getBaseValue() != maxHealth) {
                boolean grew = maxHealth > health.getBaseValue();
                health.setBaseValue(maxHealth);
                if (grew) {
                    this.knocker.setHealth((float)maxHealth);
                } else if ((double)this.knocker.getHealth() > maxHealth) {
                    this.knocker.setHealth((float)maxHealth);
                }
            }

            EntityAttributeInstance armor = this.knocker.getAttributeInstance(EntityAttributes.GENERIC_ARMOR);
            if (armor != null) {
                armor.setBaseValue(phase.ordinal() >= KnockerPhase.OBSESSION.ordinal() ? 12.0 : 6.0);
            }
        }
    }
}
