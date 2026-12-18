package com.wemmbudweller.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.berserk.BerserkState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.Optional;

/** /wemmbu attack <forward|overhead|running|horizontal|combo|ambush|leap> | ability <orbital|bomber|timewarp|cloak|doppelganger> | spear <flail|diamond|netherite> | spearmove <diamond_thrust|diamond_dash|diamond_throw|netherite_impale|netherite_throw|shadow_dash> | hunt | calm | false | vanish | teleport | blitz | rod | posture <0-3|auto> | berserk <start [redEyes headShake]|move <name>|off|reset|status> | status : admin/testing tools (permission level 2). */
public final class WemmbuCommand {
    private WemmbuCommand() {}

    private interface Action { int run(ServerLevel level, ServerPlayer player, WemmbuDwellerEntity d, CommandSourceStack src); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("wemmbu").requires(s -> s.hasPermission(2));
        var attack = Commands.literal("attack");
        for (AttackType t : AttackType.values()) {
            attack.then(Commands.literal(t.name().toLowerCase(java.util.Locale.ROOT)).executes(c -> exec(c, (l, p, d, s) -> {
                d.getDwellerBrain().forceAttack(l, p, t);
                return msg(s, "Attack: " + t.name().toLowerCase(java.util.Locale.ROOT));
            })));
        }
        var ability = Commands.literal("ability");
        for (String n : new String[]{"orbital", "bomber", "timewarp", "cloak", "doppelganger"}) {
            ability.then(Commands.literal(n).executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceAbility(l, p, n)))));
        }
        var spear = Commands.literal("spear");
        String[] weaponNames = {"flail", "diamond", "netherite"};
        for (int i = 0; i < weaponNames.length; i++) {
            final int w = i;
            spear.then(Commands.literal(weaponNames[i]).executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceWeapon(l, p, w)))));
        }
        var spearMove = Commands.literal("spearmove");
        for (com.wemmbudweller.entity.ability.SpearMove m : com.wemmbudweller.entity.ability.SpearMove.values()) {
            spearMove.then(Commands.literal(m.name().toLowerCase(java.util.Locale.ROOT)).executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceSpearMove(l, p, m)))));
        }
        dispatcher.register(root.then(attack).then(ability).then(spear).then(spearMove).then(berserk())); // merged by Brigadier with the registration below
        dispatcher.register(Commands.literal("wemmbu").requires(s -> s.hasPermission(2))
                .then(Commands.literal("hunt").executes(c -> exec(c, (l, p, d, s) -> { d.getDwellerBrain().forceHunt(l, p); return msg(s, "The hunt begins."); })))
                .then(Commands.literal("calm").executes(c -> exec(c, (l, p, d, s) -> { d.getDwellerBrain().calm(l); return msg(s, "He calms down."); })))
                .then(Commands.literal("false").executes(c -> exec(c, (l, p, d, s) ->
                        msg(s, d.getDwellerBrain().forceFalseWemmbu(l, p) ? "A False Wemmbu appears." : "No suitable spot (or one already exists)."))))
                .then(Commands.literal("blitz").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceBlitz(l, p)))))
                .then(Commands.literal("rod").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceRod(l, p)))))
                .then(Commands.literal("grudge").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceGrudge(l, p, false))))
                        .then(Commands.literal("retaliate").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().forceGrudge(l, p, true))))))
                .then(Commands.literal("vanish").executes(c -> exec(c, (l, p, d, s) -> { d.getDwellerBrain().vanish(l, 100, true); return msg(s, "He vanishes."); })))
                .then(Commands.literal("teleport").executes(c -> exec(c, (l, p, d, s) -> {
                    boolean ok = d.getDwellerBrain().teleport.teleportNear(l, d, p, 4, 10, true);
                    return msg(s, ok ? "Teleported." : "Teleport failed or on cooldown.");
                })))
                .then(Commands.literal("posture")
                        .then(Commands.literal("auto").executes(c -> exec(c, (l, p, d, s) -> { d.posture().force(-1, 0); return msg(s, "Posture: automatic (roof detection)."); })))
                        .then(Commands.argument("tier", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 3)).executes(c -> {
                            final int tier = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "tier");
                            return exec(c, (l, p, d, s) -> { d.posture().force(tier, 400); return msg(s, "Posture held at tier " + tier + " for 20 s (0 stand, 1 crouch, 2 deep crouch, 3 crawl)."); });
                        })))
                .then(Commands.literal("status").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().describe())))));
    }

    /**
     * /wemmbu berserk start [redEyes headShake]  - skip the health / hit / 10 % conditions and start the Skyward Scream now (the two eye / head rolls stay random
     *                                               unless both are given); the nearest Dweller is made to hunt you first
     * /wemmbu berserk move <chase|heavy_punch|double_smash|rage_swing|grab_slam|recovery|ground_pound|rage_lunge|feral_sprint|rage_roar|stare>
     * /wemmbu berserk off | reset | status
     */
    private static LiteralArgumentBuilder<CommandSourceStack> berserk() {
        var b = Commands.literal("berserk");
        b.then(Commands.literal("start")
                .executes(c -> exec(c, (l, p, d, s) -> startBerserk(l, p, d, s, null, null)))
                .then(Commands.argument("redEyes", BoolArgumentType.bool())
                        .then(Commands.argument("headShake", BoolArgumentType.bool()).executes(c -> {
                            final boolean red = BoolArgumentType.getBool(c, "redEyes");
                            final boolean shake = BoolArgumentType.getBool(c, "headShake");
                            return exec(c, (l, p, d, s) -> startBerserk(l, p, d, s, red, shake));
                        }))));
        var move = Commands.literal("move");
        for (BerserkState st : BerserkState.values()) {
            if (st == BerserkState.NONE || st == BerserkState.TRANSFORM) continue;
            final String name = st.name().toLowerCase(java.util.Locale.ROOT);
            move.then(Commands.literal(name).executes(c -> exec(c, (l, p, d, s) -> {
                if (!d.getDwellerBrain().berserk.forceMove(l, p, st)) {
                    s.sendFailure(Component.literal("Berserker Mode is not running (or he is still in the scream). Use /wemmbu berserk start first."));
                    return 0;
                }
                return msg(s, "Berserker move: " + name);
            })));
        }
        b.then(move);
        b.then(Commands.literal("off").executes(c -> exec(c, (l, p, d, s) -> {
            d.getDwellerBrain().berserk.end(l);
            return msg(s, "Berserker Mode ended; every Berserker sound is stopped.");
        })));
        b.then(Commands.literal("reset").executes(c -> exec(c, (l, p, d, s) -> {
            d.getDwellerBrain().berserk.resetEncounter();
            return msg(s, "Encounter reset: the hit counter and the once-per-encounter flag start fresh.");
        })));
        b.then(Commands.literal("status").executes(c -> exec(c, (l, p, d, s) -> msg(s, d.getDwellerBrain().berserk.describe()))));
        return b;
    }

    private static int startBerserk(ServerLevel l, ServerPlayer p, WemmbuDwellerEntity d, CommandSourceStack s, Boolean red, Boolean shake) {
        if (d.getDwellerBrain().berserk.active()) {
            s.sendFailure(Component.literal("He is already berserk (/wemmbu berserk off to end it)."));
            return 0;
        }
        d.getDwellerBrain().forceHunt(l, p);
        d.getDwellerBrain().berserk.begin(l, p, l.getGameTime(), red, shake);
        return msg(s, "Berserker Mode: Skyward Scream (1.5 s), then the chase." + (red != null ? " Red eyes: " + red + ", head shake: " + shake + "." : " Red eyes and head shake rolled at random."));
    }

    private static int msg(CommandSourceStack s, String text) {
        s.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int exec(CommandContext<CommandSourceStack> ctx, Action action) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player;
        try {
            player = src.getPlayerOrException();
        } catch (Exception e) {
            src.sendFailure(Component.literal("Run this as a player."));
            return 0;
        }
        ServerLevel level = src.getLevel();
        Optional<WemmbuDwellerEntity> nearest = level.getEntitiesOfClass(WemmbuDwellerEntity.class,
                new AABB(player.blockPosition()).inflate(256)).stream()
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(player)));
        if (nearest.isEmpty()) {
            src.sendFailure(Component.literal("No Wemmbu Dweller within 256 blocks. Use /summon wemmbu_dweller:wemmbu_dweller"));
            return 0;
        }
        return action.run(level, player, nearest.get(), src);
    }
}
