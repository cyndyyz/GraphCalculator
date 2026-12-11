package com.cyndyy.graphcalculator.client;

import com.cyndyy.graphcalculator.calc.Calc;
import com.cyndyy.graphcalculator.calc.Graph;
import com.cyndyy.graphcalculator.calc.GraphView;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.Map;

public class GraphCalculatorClient implements ClientModInitializer {

	private static final Calc CALC = new Calc();
	private static GraphView view = new GraphView();

	private static final int GRAPH_COLS = 42;
	private static final int GRAPH_ROWS = 10;

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(
					LiteralArgumentBuilder.<FabricClientCommandSource>literal("calc")
							.executes(context -> {
								sendHelp(context.getSource());
								return 1;
							})
							.then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument(
											"expression", StringArgumentType.greedyString())
									.executes(GraphCalculatorClient::runCalc))
			);

			dispatcher.register(
					LiteralArgumentBuilder.<FabricClientCommandSource>literal("graph")
							.executes(context -> {
								sendHelp(context.getSource());
								return 1;
							})
							.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("gui")
									.executes(ctx -> {
										openGui();
										return 1;
									}))
							.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("ctl")
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("zoom_in")
											.executes(ctx -> updateView(ctx.getSource(), "zoom_in")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("zoom_out")
											.executes(ctx -> updateView(ctx.getSource(), "zoom_out")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("left")
											.executes(ctx -> updateView(ctx.getSource(), "left")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("right")
											.executes(ctx -> updateView(ctx.getSource(), "right")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("up")
											.executes(ctx -> updateView(ctx.getSource(), "up")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("down")
											.executes(ctx -> updateView(ctx.getSource(), "down")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("autoy")
											.executes(ctx -> updateView(ctx.getSource(), "autoy")))
									.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("reset")
											.executes(ctx -> updateView(ctx.getSource(), "reset")))
							)
							.then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument(
											"expression", StringArgumentType.greedyString())
									.executes(GraphCalculatorClient::runGraph))
			);
		});
	}

	private static void openGui() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(new GraphScreen(CALC, view, updated -> view = updated)));
	}

	private static int runCalc(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		String text = StringArgumentType.getString(context, "expression").trim();
		try {
			if (text.equalsIgnoreCase("help")) {
				sendHelp(source);
				return 1;
			}
			if (text.equalsIgnoreCase("clear")) {
				CALC.clear();
				source.sendFeedback(Component.literal("Calculator cleared (variables and functions removed)"));
				return 1;
			}
			if (text.equalsIgnoreCase("list")) {
				List<String> saved = CALC.describeSaved();
				if (saved.isEmpty()) {
					source.sendFeedback(Component.literal("Nothing saved yet"));
				}
				for (String line : saved) {
					source.sendFeedback(Component.literal(line));
				}
				return 1;
			}
			source.sendFeedback(Component.literal(CALC.run(text)));
			return 1;
		} catch (Calc.CalcException ex) {
			source.sendError(Component.literal(ex.getMessage()));
			return 0;
		}
	}

	private static int runGraph(CommandContext<FabricClientCommandSource> context) {
		FabricClientCommandSource source = context.getSource();
		String raw = StringArgumentType.getString(context, "expression").trim();

		String expr = raw;
		double xmin = -GraphView.DEFAULT_X;
		double xmax = GraphView.DEFAULT_X;
		double ymin = Double.NaN;
		double ymax = Double.NaN;

		try {
			int at = raw.lastIndexOf('@');
			if (at >= 0) {
				expr = raw.substring(0, at).trim();
				String[] parts = raw.substring(at + 1).trim().split("\\s+");
				if (parts.length != 2 && parts.length != 4) {
					throw new Calc.CalcException("After @ give x min and x max, and optionally y min and y max");
				}
				xmin = CALC.evaluate(parts[0], Map.of());
				xmax = CALC.evaluate(parts[1], Map.of());
				if (parts.length == 4) {
					ymin = CALC.evaluate(parts[2], Map.of());
					ymax = CALC.evaluate(parts[3], Map.of());
				}
			}

			expr = expr.replaceFirst("(?i)^\\s*y\\s*=", "").trim();
			if (expr.isEmpty()) {
				throw new Calc.CalcException("Write a function of x, like /graph x^2");
			}

			GraphView next = new GraphView();
			next.set(expr, xmin, xmax, ymin, ymax);
			drawAndCommit(source, next);
			return 1;
		} catch (Calc.CalcException ex) {
			source.sendError(Component.literal(ex.getMessage()));
			return 0;
		}
	}

	private static int updateView(FabricClientCommandSource source, String action) {
		if (!view.hasGraph()) {
			source.sendError(Component.literal("No active graph. Draw one first with /graph <f(x)>"));
			return 0;
		}

		GraphView next = view.copy();
		switch (action) {
			case "zoom_in" -> {
				if (!next.zoom(0.5)) {
					source.sendError(Component.literal("Maximum zoom reached"));
					return 0;
				}
			}
			case "zoom_out" -> {
				if (!next.zoom(2.0)) {
					source.sendError(Component.literal("Minimum zoom reached"));
					return 0;
				}
			}
			case "left" -> next.panX(-0.25);
			case "right" -> next.panX(0.25);
			case "up" -> {
				if (!next.panY(0.25)) {
					return 0;
				}
			}
			case "down" -> {
				if (!next.panY(-0.25)) {
					return 0;
				}
			}
			case "autoy" -> next.autoY();
			case "reset" -> next.reset();
		}

		try {
			drawAndCommit(source, next);
			return 1;
		} catch (Calc.CalcException ex) {
			source.sendError(Component.literal(ex.getMessage()));
			return 0;
		}
	}

	private static void drawAndCommit(FabricClientCommandSource source, GraphView next) {
		Graph.Plot plot = Graph.plot(
				CALC, next.expr(), next.xmin(), next.xmax(), next.ymin(), next.ymax(), GRAPH_COLS, GRAPH_ROWS);
		next.remember(plot);
		view = next;

		source.sendFeedback(Component.literal("y = " + view.expr()).withStyle(ChatFormatting.GOLD));

		List<List<Graph.Cell>> grid = plot.grid();
		for (int r = 0; r < grid.size(); r++) {
			MutableComponent rowText = Component.empty();
			for (Graph.Cell cell : grid.get(r)) {
				ChatFormatting color = cell.hasCurve()
						? (cell.hasAxis() ? ChatFormatting.WHITE : ChatFormatting.AQUA)
						: (cell.hasAxis() ? ChatFormatting.DARK_GRAY : ChatFormatting.BLACK);

				String tip = "x = " + Calc.format(cell.x()) + "\ny = " + Calc.format(cell.y());
				rowText.append(Component.literal(String.valueOf(cell.ch())).withStyle(style -> style
						.withColor(color)
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(tip)))));
			}
			if (r == 0) {
				rowText.append(Component.literal("  " + Calc.format(plot.ymax())).withStyle(ChatFormatting.GRAY));
			} else if (r == grid.size() - 1) {
				rowText.append(Component.literal("  " + Calc.format(plot.ymin())).withStyle(ChatFormatting.GRAY));
			}
			source.sendFeedback(rowText);
		}

		String xBounds = "x: [" + Calc.format(plot.xmin()) + " to " + Calc.format(plot.xmax()) + "]";
		source.sendFeedback(Component.literal(xBounds).withStyle(ChatFormatting.GRAY));

		MutableComponent controls = Component.empty()
				.append(button("[GUI]", "/graph gui", "Open interactive full-screen graph", ChatFormatting.LIGHT_PURPLE))
				.append("  ")
				.append(button("[+]", "/graph ctl zoom_in", "Zoom in (2x)", ChatFormatting.GREEN))
				.append(" ")
				.append(button("[-]", "/graph ctl zoom_out", "Zoom out (0.5x)", ChatFormatting.GREEN))
				.append("  ")
				.append(button("[←]", "/graph ctl left", "Pan left", ChatFormatting.AQUA))
				.append(" ")
				.append(button("[→]", "/graph ctl right", "Pan right", ChatFormatting.AQUA))
				.append(" ")
				.append(button("[↑]", "/graph ctl up", "Pan up", ChatFormatting.AQUA))
				.append(" ")
				.append(button("[↓]", "/graph ctl down", "Pan down", ChatFormatting.AQUA))
				.append("  ")
				.append(button("[Auto Y]", "/graph ctl autoy", "Fit Y range automatically", ChatFormatting.YELLOW))
				.append(" ")
				.append(button("[Reset]", "/graph ctl reset", "Reset window to [-10, 10]", ChatFormatting.RED));

		source.sendFeedback(controls);
	}

	private static MutableComponent button(String label, String command, String tooltip, ChatFormatting color) {
		return Component.literal(label).withStyle(style -> style
				.withColor(color)
				.withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(tooltip))));
	}

	private static void sendHelp(FabricClientCommandSource source) {
		String[] lines = {
				"/calc <math>   example: /calc 2*(3+4)^2",
				"Variables: /calc a = 5     Functions: /calc f(x) = x^2 + 1",
				"Last answer: ans     Constants: pi, e, tau, phi",
				"Functions: sin cos tan sqrt abs ln log round floor ceil min max sum avg gcd lcm fact ...",
				"/calc list   shows what you saved     /calc clear   removes it",
				"/graph <function of x>   example: /graph sin(x)",
				"/graph <f(x)> @ xmin xmax [ymin ymax]   example: /graph x^3 @ -3 3 -10 10",
				"/graph gui   opens the interactive graph window"
		};
		for (String line : lines) {
			source.sendFeedback(Component.literal(line));
		}
	}
}