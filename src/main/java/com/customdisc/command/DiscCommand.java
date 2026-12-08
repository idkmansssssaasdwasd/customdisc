package com.customdisc.command;

import com.customdisc.ModComponents;
import com.customdisc.ModItems;
import com.customdisc.YoutubeData;
import com.customdisc.YoutubeUtil;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** /customdisc <youtube link> : open to everybody, no limits, no cooldown. */
public final class DiscCommand {
	private DiscCommand() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("customdisc")
				.then(Commands.argument("link", StringArgumentType.greedyString())
						.executes(DiscCommand::run)));
	}

	private static int run(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayerOrException();
		String link = StringArgumentType.getString(ctx, "link").trim();

		YoutubeUtil.Ref ref = YoutubeUtil.parse(link);
		if (ref == null) {
			source.sendFailure(Component.literal("That doesn't look like a valid YouTube link."));
			return 0;
		}

		MinecraftServer server = source.getServer();
		source.sendSuccess(() -> Component.literal("Creating your disc...").withStyle(ChatFormatting.GRAY), false);

		// The title lookup is a web request, so it must never run on the server thread.
		CompletableFuture.supplyAsync(() -> YoutubeUtil.fetchTitle(ref))
				.whenComplete((title, error) -> server.execute(() -> {
					String finalTitle = (title == null || error != null)
							? "YouTube " + (ref.videoId() != null ? ref.videoId() : "playlist")
							: title;
					give(player, ref, finalTitle);
				}));
		return 1;
	}

	private static void give(ServerPlayer player, YoutubeUtil.Ref ref, String rawTitle) {
		String title = rawTitle.length() > 100 ? rawTitle.substring(0, 100) : rawTitle;
		ItemStack stack = new ItemStack(ModItems.YOUTUBE_DISC);
		stack.set(ModComponents.YOUTUBE, new YoutubeData(ref.url(), title));
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(s -> s.withItalic(false)));
		stack.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("YouTube disc").withStyle(ChatFormatting.GRAY),
				Component.literal(ref.url()).withStyle(ChatFormatting.DARK_GRAY))));

		if (!player.getInventory().add(stack)) {
			player.drop(stack, false);
		}
		player.displayClientMessage(Component.literal("Gave you a disc: " + title).withStyle(ChatFormatting.GREEN), false);
	}
}
