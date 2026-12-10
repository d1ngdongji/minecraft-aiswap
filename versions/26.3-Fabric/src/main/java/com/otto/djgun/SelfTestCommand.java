package com.otto.djgun;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.throwables.MixinError;

/**
 * Runs the borrowed-AI driver synchronously so a console can probe a mob in a loaded chunk
 * even without a player nearby. Reports displacement over the probe.
 */
final class SelfTestCommand {
    private static final int DRIVER_TICKS = 60;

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
        try {
            Class.forName("net.minecraft.world.entity.ConversionType");
        } catch (ClassNotFoundException | LinkageError | MixinError error) {
            ctx.getSource().sendFailure(Component.literal("selftest: conversionClassLoad=FAILED(" + error + ")"));
            return 0;
        }

        var profile = EntityHosts.current(mob);
        Vec3 before = mob.position();
        TestSubject subject = (TestSubject) mob;
        int ticks = 0;
        while (ticks < DRIVER_TICKS && subject.aiswap$tickDriver()) ticks++;
        Vec3 after = mob.position();
        var result = Component.literal(String.format(Locale.ROOT,
            "selftest: profile=%s ticks=%d/%d moved=%.3f  %s -> %s  %s  conversionClassLoad=ok  entityConversion=notRun",
            profile, ticks, DRIVER_TICKS, before.distanceTo(after), format(before), format(after), MobDriver.donorState(mob)));
        if (ticks < DRIVER_TICKS) {
            ctx.getSource().sendFailure(result.append("  Borrowed AI driver did not complete the probe."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> result, false);
        return ticks;
    }

    private static String format(Vec3 vec) {
        return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", vec.x, vec.y, vec.z);
    }
}
