package dev.skydock.client;

import dev.skydock.block.EngineKind;
import net.minecraft.core.BlockPos;
import java.util.UUID;

/** One engine as the sound loops know it: its ship, its hull cell, its kind and its formed size (0 for an old engine). */
record HeardEngine(UUID ship, BlockPos cell, EngineKind kind, int formed) {}
