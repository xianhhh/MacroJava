package xh.xianhhh;

import xh.xianhhh.macro.CompileAssert;
import xh.xianhhh.macro.ConstExpr;

/** The build executes these checks even though main never calls them. */
public final class BuildChecks {
    @ConstExpr("8080")
    private static int port;

    @ConstExpr(values = {"2", "3", "5", "7"})
    private static int[] primes;

    @CompileAssert(message = "port must be between 1 and 65535")
    private static boolean validPort() {
        return port >= 1 && port <= 65535;
    }

    @CompileAssert(message = "prime table must have four entries and start with 2")
    private static boolean validTable() {
        return primes.length == 4 && primes[0] == 2;
    }

    public static void main(String[] args) {
        System.out.println("Build assertions passed: port=" + port + ", table length=" + primes.length);
    }
}
