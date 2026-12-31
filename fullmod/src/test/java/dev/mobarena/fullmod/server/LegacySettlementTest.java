package dev.mobarena.fullmod.server;

import java.util.Comparator;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class LegacySettlementTest {
    private record Contact(int id, double fraction) {}
    private static final Comparator<Contact> BY_CONTACT = Comparator.comparingDouble(Contact::fraction)
            .thenComparingInt(Contact::id);

    @Test public void ravagerChargeSpendsOneContactAcrossAllSweptSegments() {
        var charge = new V8RoleERuntime.ChargeContact();
        var near = new Contact(5, .2);
        var far = new Contact(2, .7);
        assertNull(charge.first(List::of, BY_CONTACT));
        assertSame(near, charge.first(() -> List.of(far, near), BY_CONTACT));
        assertNull(charge.first(() -> List.of(near, far), BY_CONTACT));
        assertNull(charge.first(() -> List.of(new Contact(7, 0)), BY_CONTACT));
    }

    @Test public void blockedFirstContactCannotRedirectTheChargeToAnotherEnemy() {
        var charge = new V8RoleERuntime.ChargeContact();
        var blocked = new Contact(2, 0);
        var other = new Contact(3, 0);
        assertSame(blocked, charge.first(() -> List.of(other, blocked), BY_CONTACT));
        // No successful damage callback for a spell shield.
        assertNull(charge.first(() -> List.of(other), BY_CONTACT));
        assertSame(other, new V8RoleERuntime.ChargeContact().first(() -> List.of(other), BY_CONTACT));
    }
}
