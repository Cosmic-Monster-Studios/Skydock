package dev.skydock.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class SkydockCommandsTest {
    /** The command is spelled as the texts are; the first spelling goes on working in the command blocks and scripts that use it. */
    @Test void theHarborListAnswersToBothSpellings() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        SkydockCommands.register(dispatcher);
        for (String spelling : List.of("harbor", "harbour")) {
            var node = dispatcher.findNode(List.of("skydock", spelling, "list"));
            assertNotNull(node, "/skydock " + spelling + " list"); assertNotNull(node.getCommand(), spelling);
        }
    }
}
