package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import static org.junit.jupiter.api.Assertions.*;

class RivalCollisionTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void rivalsAreLeftOutOfTheDamageButOthersAreNot() {
        Ship a = new Ship(), b = new Ship(), c = new Ship();
        BiPredicate<Ship, Ship> rivals = (x, y) -> Set.of(a, b).contains(x) && Set.of(a, b).contains(y);
        assertEquals(List.of(c), ShipDamage.breakableNeighbours(a, List.of(b, c), rivals));
        assertEquals(List.of(a, b), ShipDamage.breakableNeighbours(c, List.of(a, b), rivals), "a racer ramming a bystander breaks as before");
    }
}
