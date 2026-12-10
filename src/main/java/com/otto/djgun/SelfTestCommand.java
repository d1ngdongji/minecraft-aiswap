package com.otto.djgun;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Diagnostic: runs the borrowed-AI driver for a fixed number of ticks inside the command call.
 *
 * <p>Dedicated servers do not tick entities in a loaded-but-playerless chunk, so the normal
 * per-tick path cannot be observed remotely. This entry point exercises exactly the same driver call
 * that {@code LivingEntity.tick} would make, which is enough to prove the AI actually steers the host.
 */
final class SelfTestCommand {
    private SelfTestCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("selftest")
            .then(Commands.argument("mob", UuidArgument.uuid())
                .executes(SelfTestCommand::run));
    }

    private static int run(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = ctx.getSource().getLevel().getEntity(UuidArgument.getUuid(ctx, "mob"));
        if (!(entity instanceof Mob mob)) {
            ctx.getSource().sendFailure(Component.literal("Not a mob with that uuid."));
            return 0;
        }
        Vec3 before = mob.position();
        TestSubject subject = (TestSubject) mob;
        int ticks = 0;
        for (int i = 0; i < 60; i++) {
            if (!subject.aiswap$tickDriver()) break;
            ticks++;
        }
        Vec3 after = mob.position();
        final int ranTicks = ticks;
        final double moved = before.distanceTo(after);
        final String profile = String.valueOf(EntityHosts.current(mob));
        final String donor = String.valueOf(MobDriver.donorState(mob));
        // Forcing the conversion class to load proves DriverConversionMixin still applies: a stale
        // target fails here instead of crashing later, the first time some mob actually converts.
        String probe;
        try {
            Class.forName("net.minecraft.world.entity.ConversionType");
            probe = "conversionMixin=ok";
        } catch (Throwable error) {
            probe = "conversionMixin=FAILED(" + error + ")";
        }
        final String conversion = probe;
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
            "selftest: profile=%s ticks=%d moved=%.3f  %s -> %s",
            profile, ranTicks, moved,
            format(before), format(after)) + "  " + donor + "  " + conversion), false);
        return ticks;
    }

    private static String format(Vec3 vec) {
        return String.format("(%.2f, %.2f, %.2f)", vec.x, vec.y, vec.z);
    }
}
