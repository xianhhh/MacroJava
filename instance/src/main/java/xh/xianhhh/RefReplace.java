package xh.xianhhh;

import xh.xianhhh.macro.ConstExpr;

import java.lang.reflect.Field;

/** Class-level constexpr: calls such as PI() in main become constants at build time. */
@ConstExpr
public class RefReplace {

    public static double PI() {
        return getDouble("PI");
    }

    public static double E() {
        return getDouble("E");
    }

    public static double PHI() {
        return getDouble("PHI");
    }

    public static double SQRT_2() {
        return getDouble("SQRT_2");
    }

    public static double SQRT_3() {
        return getDouble("SQRT_3");
    }

    public static double SQRT_5() {
        return getDouble("SQRT_5");
    }

    public static double INV_SQRT_2() {
        return getDouble("INV_SQRT_2");
    }

    public static double LN_2() {
        return getDouble("LN_2");
    }

    public static double LN_10() {
        return getDouble("LN_10");
    }

    public static double LOG10_2() {
        return getDouble("LOG10_2");
    }

    public static double LOG2_E() {
        return getDouble("LOG2_E");
    }

    public static double LOG10_E() {
        return getDouble("LOG10_E");
    }

    public static double DEG_TO_RAD() {
        return getDouble("DEG_TO_RAD");
    }

    public static double RAD_TO_DEG() {
        return getDouble("RAD_TO_DEG");
    }

    public static double EULER_MASCHERONI() {
        return getDouble("EULER_MASCHERONI");
    }

    public static double CATALAN() {
        return getDouble("CATALAN");
    }

    public static double APERY() {
        return getDouble("APERY");
    }

    public static double FEIGENBAUM() {
        return getDouble("FEIGENBAUM");
    }

    public static double FEIGENBAUM_ALPHA() {
        return getDouble("FEIGENBAUM_ALPHA");
    }

    public static double GLAISHER() {
        return getDouble("GLAISHER");
    }

    public static double KHINCHIN() {
        return getDouble("KHINCHIN");
    }

    public static double TWIN_PRIME() {
        return getDouble("TWIN_PRIME");
    }

    public static double PLASTIC() {
        return getDouble("PLASTIC");
    }

    public static double ANGLE_30() {
        return getDouble("ANGLE_30");
    }

    public static double ANGLE_45() {
        return getDouble("ANGLE_45");
    }

    public static double ANGLE_60() {
        return getDouble("ANGLE_60");
    }

    public static double ANGLE_90() {
        return getDouble("ANGLE_90");
    }

    public static double ANGLE_180() {
        return getDouble("ANGLE_180");
    }

    public static double ANGLE_270() {
        return getDouble("ANGLE_270");
    }

    public static double ANGLE_360() {
        return getDouble("ANGLE_360");
    }

    public static double POSITIVE_INFINITY() {
        return getDouble("POSITIVE_INFINITY");
    }

    public static double NEGATIVE_INFINITY() {
        return getDouble("NEGATIVE_INFINITY");
    }

    public static double NaN() {
        return getDouble("NaN");
    }

    public static double MAX_VALUE() {
        return getDouble("MAX_VALUE");
    }

    public static double MIN_VALUE() {
        return getDouble("MIN_VALUE");
    }

    public static double EPSILON() {
        return getDouble("EPSILON");
    }

    public static double HALF() {
        return getDouble("HALF");
    }

    public static double QUARTER() {
        return getDouble("QUARTER");
    }

    public static double TENTH() {
        return getDouble("TENTH");
    }

    public static double HUNDREDTH() {
        return getDouble("HUNDREDTH");
    }

    public static double THOUSANDTH() {
        return getDouble("THOUSANDTH");
    }

    public static int ZERO() {
        return getInt("ZERO");
    }

    public static int ONE() {
        return getInt("ONE");
    }

    public static int TWO() {
        return getInt("TWO");
    }

    public static int TEN() {
        return getInt("TEN");
    }

    public static int HUNDRED() {
        return getInt("HUNDRED");
    }

    public static int THOUSAND() {
        return getInt("THOUSAND");
    }

    public static long FACT_10() {
        return getLong("FACT_10");
    }

    public static long FACT_20() {
        return getLong("FACT_20");
    }

    private static Field field(String name) {
        try {
            Field f = Consts.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new RuntimeException(e);
        }
    }

    private static double getDouble(String name) {
        try {
            return field(name).getDouble(null);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private static int getInt(String name) {
        try {
            return field(name).getInt(null);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private static long getLong(String name) {
        try {
            return field(name).getLong(null);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public static void main(String[] args) {
        if (PI() != Math.PI || HUNDRED() != 100 || FACT_20() != 2432902008176640000L)
            throw new AssertionError("reflective constants did not match");
        String formatted = String.format(
            "PI=%.15f%nE=%.15f%nPHI=%.15f%nSQRT_2=%.15f%nSQRT_3=%.15f%nSQRT_5=%.15f%nINV_SQRT_2=%.15f%nLN_2=%.15f%nLN_10=%.15f%nLOG10_2=%.15f%nLOG2_E=%.15f%nLOG10_E=%.15f%nDEG_TO_RAD=%.15f%nRAD_TO_DEG=%.15f%nEULER_MASCHERONI=%.15f%nCATALAN=%.15f%nAPERY=%.15f%nFEIGENBAUM=%.15f%nFEIGENBAUM_ALPHA=%.15f%nGLAISHER=%.15f%nKHINCHIN=%.15f%nTWIN_PRIME=%.15f%nPLASTIC=%.15f%nANGLE_30=%.15f%nANGLE_45=%.15f%nANGLE_60=%.15f%nANGLE_90=%.15f%nANGLE_180=%.15f%nANGLE_270=%.15f%nANGLE_360=%.15f%nPOSITIVE_INFINITY=%f%nNEGATIVE_INFINITY=%f%nNaN=%f%nMAX_VALUE=%.15e%nMIN_VALUE=%.15e%nEPSILON=%.15e%nHALF=%.15f%nQUARTER=%.15f%nTENTH=%.15f%nHUNDREDTH=%.15f%nTHOUSANDTH=%.15f%nZERO=%d%nONE=%d%nTWO=%d%nTEN=%d%nHUNDRED=%d%nTHOUSAND=%d%nFACT_10=%d%nFACT_20=%d",
            PI(), E(), PHI(), SQRT_2(), SQRT_3(), SQRT_5(), INV_SQRT_2(),
            LN_2(), LN_10(), LOG10_2(), LOG2_E(), LOG10_E(),
            DEG_TO_RAD(), RAD_TO_DEG(), EULER_MASCHERONI(), CATALAN(), APERY(),
            FEIGENBAUM(), FEIGENBAUM_ALPHA(), GLAISHER(), KHINCHIN(), TWIN_PRIME(), PLASTIC(),
            ANGLE_30(), ANGLE_45(), ANGLE_60(), ANGLE_90(), ANGLE_180(), ANGLE_270(), ANGLE_360(),
            POSITIVE_INFINITY(), NEGATIVE_INFINITY(), NaN(), MAX_VALUE(), MIN_VALUE(), EPSILON(),
            HALF(), QUARTER(), TENTH(), HUNDREDTH(), THOUSANDTH(),
            ZERO(), ONE(), TWO(), TEN(), HUNDRED(), THOUSAND(),
            FACT_10(), FACT_20());
        System.out.println(formatted);
    }
}
