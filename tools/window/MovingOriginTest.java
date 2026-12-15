import com.farlands.g1.window.MovingOrigin;
import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.MovingOrigin.Change;
import com.farlands.g1.window.MovingOrigin.Origin;
import com.farlands.g1.window.MovingOrigin.Request;

import java.math.BigInteger;
import java.util.HashSet;
import java.util.Set;

class MovingOriginTest {
    private static final int RADIUS = 8;

    public static void main(String[] args) {
        BigInteger zero = BigInteger.ZERO;
        BigInteger extreme = BigInteger.TEN.pow(309);
        Address near = Address.fromBlocks(BigInteger.valueOf(100), zero, zero);
        Address far = Address.fromBlocks(extreme, extreme.negate(), extreme);
        check(Address.fromBlocks(BigInteger.valueOf(-1), zero, zero).x()
                .equals(BigInteger.valueOf(-1)), "negative block mapping");

        MovingOrigin<Address> window = new MovingOrigin<>(RADIUS);
        Change<Address> initial = window.commit(origin(near));
        check(expected(near).equals(addresses(initial)), "initial sphere");
        fill(window, initial);
        Address nearHandle = window.get(0, 0, 0);
        Change<Address> fractional = window.commit(new Origin(near, 4.5, 0, 0));
        check(fractional.entered() == 0 && fractional.left() == 0
                && window.get(0, 0, 0) == nearHandle, "same-section move");

        Address nearNext = near.plus(1, 0, 0);
        Change<Address> nearStep = window.commit(origin(nearNext));
        check(nearStep.entered() == 197 && nearStep.left() == 197
                && window.get(-1, 0, 0) == nearHandle, "near section move");
        check(nearStep.released().size() == 197 && nearStep.released().stream()
                .allMatch(released -> released.address() == released.section()),
                "departing data is returned under its permanent address");

        Change<Address> jump = window.commit(origin(far));
        check(window.origin().section().equals(far) && window.get(0, 0, 0) == null,
                "cold jump commits before data");
        check(addresses(jump).equals(expected(far)) && jump.requests().size() == 2109,
                "cold jump only requests destination");
        check(new HashSet<>(jump.cancelled()).equals(new HashSet<>(nearStep.requests())),
                "cold jump cancels unneeded requests");
        for (Request request : nearStep.requests()) {
            check(!window.complete(request, request.address()), "reject late completion");
        }
        for (Request request : jump.requests().subList(0, 7)) {
            Address address = request.address();
            int distance = address.x().subtract(far.x()).abs().intValueExact()
                    + address.y().subtract(far.y()).abs().intValueExact()
                    + address.z().subtract(far.z()).abs().intValueExact();
            check(distance <= 1, "landing neighbors requested first");
        }
        fill(window, jump);
        Address farHandle = window.get(0, 0, 0);
        Address farNext = far.plus(1, 0, 0);
        Change<Address> farStep = window.commit(origin(farNext));
        check(farStep.entered() == nearStep.entered() && farStep.left() == nearStep.left()
                && window.get(-1, 0, 0) == farHandle, "far section move");
        fill(window, farStep);

        int[][] steps = {{0, 1, 0}, {0, 0, -1}, {-1, -1, 1}, {7, -3, 5}, {15, 15, 0}};
        Address previous = farNext;
        for (int[] step : steps) {
            Address next = previous.plus(step[0], step[1], step[2]);
            Set<Address> before = expected(previous);
            Set<Address> after = expected(next);
            Set<Address> entering = new HashSet<>(after);
            entering.removeAll(before);
            Set<Address> leaving = new HashSet<>(before);
            leaving.removeAll(after);
            Change<Address> change = window.commit(origin(next));
            check(change.entered() == entering.size() && change.left() == leaving.size()
                    && addresses(change).equals(entering), "sphere difference");
            fill(window, change);
            for (Address address : after) {
                int x = address.x().subtract(next.x()).intValueExact();
                int y = address.y().subtract(next.y()).intValueExact();
                int z = address.z().subtract(next.z()).intValueExact();
                check(address.equals(window.get(x, y, z)), "slot address after move");
            }
            previous = next;
        }

        Change<Address> back = window.commit(origin(nearNext));
        Request old = nearStep.requests().getFirst();
        check(addresses(back).contains(old.address()) && !window.complete(old, old.address()),
                "reject stale request even when its address has re-entered");
        fill(window, back);
        check(window.get(0, 0, 0).equals(nearNext), "return to original world address");

        System.out.println("PASS: same-section 0/0, near and far 197/197, cold jump 2109, XYZ and stale I/O");
    }

    private static Origin origin(Address address) {
        return new Origin(address, 4, 0, 0);
    }

    private static void fill(MovingOrigin<Address> window, Change<Address> change) {
        for (Request request : change.requests()) {
            check(window.complete(request, request.address()), "active request accepted");
        }
    }

    private static Set<Address> addresses(Change<?> change) {
        Set<Address> result = new HashSet<>();
        for (Request request : change.requests()) {
            check(result.add(request.address()), "unique requests");
        }
        return result;
    }

    private static Set<Address> expected(Address center) {
        Set<Address> result = new HashSet<>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int y = -RADIUS; y <= RADIUS; y++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    if (x * x + y * y + z * z <= RADIUS * RADIUS) {
                        result.add(center.plus(x, y, z));
                    }
                }
            }
        }
        return result;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
