package com.max.cowportal;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class CowPortalMod implements ModInitializer {
    public static final String MOD_ID = "cowportal";
    public static final Identifier ITEM_ID = Identifier.of(MOD_ID, "portal_remote");
    public static final Identifier MUSIC_ID = Identifier.of(MOD_ID, "dance_theme");
    public static final SoundEvent DANCE_THEME = SoundEvent.of(MUSIC_ID);
    public static final Item PORTAL_REMOTE = Registry.register(Registries.ITEM, ITEM_ID,
            new PortalRemoteItem(new Item.Settings().maxCount(1)));

    private static final Map<UUID, Show> SHOWS = new HashMap<>();

    @Override
    public void onInitialize() {
        Registry.register(Registries.SOUND_EVENT, MUSIC_ID, DANCE_THEME);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(PORTAL_REMOTE));
        ServerTickEvents.END_SERVER_TICK.register(CowPortalMod::tickShows);
    }

    private static void startShow(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        UUID old = player.getUuid();
        Show previous = SHOWS.remove(old);
        if (previous != null) {
            Entity oldCow = world.getEntity(previous.cowId);
            if (oldCow != null) oldCow.discard();
        }

        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d spawn = player.getPos().add(look.multiply(8)).add(0, 1, 0);
        BlockPos center = BlockPos.ofFloored(spawn);
        CowEntity cow = new CowEntity(net.minecraft.entity.EntityType.COW, world);
        cow.refreshPositionAndAngles(spawn.x, spawn.y, spawn.z, player.getYaw() + 180, 0);
        cow.setCustomName(net.minecraft.text.Text.literal("ЦУЕФА — КОРОЛЬ ТАНЦПОЛА"));
        cow.setCustomNameVisible(true);
        cow.setPersistent();
        cow.setAiDisabled(true);
        cow.getAttributeInstance(EntityAttributes.SCALE).setBaseValue(4.0);
        world.spawnEntity(cow);

        world.setTimeOfDay(18000);
        world.setWeather(0, 12000, true, true);
        for (ServerPlayerEntity p : world.getPlayers()) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 20 * 81, 0, false, false, true));
        }
        // Play the soundtrack once; playSound(null, ...) broadcasts it to nearby players.
        world.playSound(null, player.getBlockPos(), DANCE_THEME, SoundCategory.RECORDS, 4.0f, 1.0f);
        SHOWS.put(old, new Show(world.getRegistryKey().getValue().toString(), cow.getUuid(), center, 0, world.getTimeOfDay(), world.isRaining(), world.isThundering()));
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, center.getX(), center.getY() + 3, center.getZ(), 500, 3.5, 4.5, 1.2, 0.08);
        world.spawnParticles(ParticleTypes.PORTAL, center.getX(), center.getY() + 3, center.getZ(), 350, 2.5, 4.0, 2.5, 0.25);
        world.spawnParticles(ParticleTypes.END_ROD, center.getX(), center.getY() + 3, center.getZ(), 100, 2.0, 3.0, 2.0, 0.04);
    }

    private static void tickShows(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Show>> it = SHOWS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Show> entry = it.next();
            Show show = entry.getValue();
            ServerWorld world = server.getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, Identifier.of(show.dimension)));
            if (world == null) { it.remove(); continue; }
            Entity entity = world.getEntity(show.cowId);
            if (!(entity instanceof CowEntity cow)) { it.remove(); continue; }
            if (show.age >= 20 * 81) {
                world.setTimeOfDay(show.originalTime);
                world.setWeather(12000, 0, show.wasRaining, show.wasThundering);
                cow.setAiDisabled(false);
                it.remove();
                continue;
            }
            int age = show.age + 1;
            double x = cow.getX(), y = cow.getY(), z = cow.getZ();
            double phase = age * 0.23;
            cow.setVelocity(0.0, age % 24 == 0 ? 0.16 : 0.0, 0.0);
            cow.setYaw((float)(Math.sin(phase) * 28 + Math.sin(phase * 0.45) * 12));
            cow.setBodyYaw(cow.getYaw());
            cow.setHeadYaw(cow.getYaw());
            if (age % 12 == 0) cow.setVelocity(cow.getVelocity().x, 0.12, cow.getVelocity().z);
            if (age % 3 == 0) {
                world.spawnParticles(ParticleTypes.NOTE, x, y + 3.3, z, 2, 0.35, 0.25, 0.35, 0.0);
                world.spawnParticles(ParticleTypes.PORTAL, x, y + 2.2, z, 10, 0.8, 1.0, 0.8, 0.08);
            }
            // Tall oval portal outline, kept alive with a rotating particle ring.
            if (age % 2 == 0) {
                for (int i = 0; i < 24; i++) {
                    double a = (Math.PI * 2.0 * i / 24.0) + age * 0.025;
                    double px = show.center.getX() + 0.5 + Math.cos(a) * 4.8;
                    double py = show.center.getY() + 4.2 + Math.sin(a) * 6.2;
                    double pz = show.center.getZ() + 0.5;
                    world.spawnParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.02, 0.02, 0.02, 0.0);
                    world.spawnParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 2, 0.12, 0.12, 0.12, 0.015);
                }
            }
            // Harmless milk-bucket-looking snowballs as a silly visual gag.
            if (age % 32 == 0) {
                for (int i = 0; i < 3; i++) {
                    SnowballEntity milk = new SnowballEntity(world, cow, new ItemStack(Items.MILK_BUCKET));
                    double angle = phase + i * (Math.PI * 2 / 3);
                    milk.setVelocity(Math.cos(angle) * 0.35, 0.42, Math.sin(angle) * 0.35);
                    world.spawnEntity(milk);
                }
            }
            if (age % 20 == 0) {
                world.spawnParticles(ParticleTypes.DRAGON_BREATH, show.center.getX() + 0.5, show.center.getY() + 3.0, show.center.getZ() + 0.5, 35, 2.2, 2.7, 1.0, 0.03);
                world.spawnParticles(ParticleTypes.WITCH, show.center.getX() + 0.5, show.center.getY() + 3.0, show.center.getZ() + 0.5, 24, 2.5, 3.0, 1.5, 0.02);
            }
            entry.setValue(new Show(show.dimension, show.cowId, show.center, age, show.originalTime, show.wasRaining, show.wasThundering));
        }
    }

    private record Show(String dimension, UUID cowId, BlockPos center, int age, long originalTime, boolean wasRaining, boolean wasThundering) {}

    public static class PortalRemoteItem extends Item {
        public PortalRemoteItem(Settings settings) { super(settings); }
        @Override
        public TypedActionResult<ItemStack> use(World world, net.minecraft.entity.player.PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && user instanceof ServerPlayerEntity player) startShow(player);
            return TypedActionResult.success(stack, world.isClient());
        }
    }
}
