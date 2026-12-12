package xh.xianhhh;

import xh.xianhhh.macro.ReflectCall;

public class RefCall {

    public static double PI() {
        return ReflectCall.getStaticFieldValue(Consts.class, "PI");
    }

    public static double E() {
        return ReflectCall.getStaticFieldValue(Consts.class, "E");
    }

    public static double PHI() {
        return ReflectCall.getStaticFieldValue(Consts.class, "PHI");
    }

    public static double SQRT_2() {
        return ReflectCall.getStaticFieldValue(Consts.class, "SQRT_2");
    }

    public static double SQRT_3() {
        return ReflectCall.getStaticFieldValue(Consts.class, "SQRT_3");
    }

    public static double SQRT_5() {
        return ReflectCall.getStaticFieldValue(Consts.class, "SQRT_5");
    }

    public static double INV_SQRT_2() {
        return ReflectCall.getStaticFieldValue(Consts.class, "INV_SQRT_2");
    }

    public static double LN_2() {
        return ReflectCall.getStaticFieldValue(Consts.class, "LN_2");
    }

    public static double LN_10() {
        return ReflectCall.getStaticFieldValue(Consts.class, "LN_10");
    }

    public static double LOG10_2() {
        return ReflectCall.getStaticFieldValue(Consts.class, "LOG10_2");
    }

    public static double LOG2_E() {
        return ReflectCall.getStaticFieldValue(Consts.class, "LOG2_E");
    }

    public static double LOG10_E() {
        return ReflectCall.getStaticFieldValue(Consts.class, "LOG10_E");
    }

    public static double DEG_TO_RAD() {
        return ReflectCall.getStaticFieldValue(Consts.class, "DEG_TO_RAD");
    }

    public static double RAD_TO_DEG() {
        return ReflectCall.getStaticFieldValue(Consts.class, "RAD_TO_DEG");
    }

    public static double EULER_MASCHERONI() {
        return ReflectCall.getStaticFieldValue(Consts.class, "EULER_MASCHERONI");
    }

    public static double CATALAN() {
        return ReflectCall.getStaticFieldValue(Consts.class, "CATALAN");
    }

    public static double APERY() {
        return ReflectCall.getStaticFieldValue(Consts.class, "APERY");
    }

    public static double FEIGENBAUM() {
        return ReflectCall.getStaticFieldValue(Consts.class, "FEIGENBAUM");
    }

    public static double FEIGENBAUM_ALPHA() {
        return ReflectCall.getStaticFieldValue(Consts.class, "FEIGENBAUM_ALPHA");
    }

    public static double GLAISHER() {
        return ReflectCall.getStaticFieldValue(Consts.class, "GLAISHER");
    }

    public static double KHINCHIN() {
        return ReflectCall.getStaticFieldValue(Consts.class, "KHINCHIN");
    }

    public static double TWIN_PRIME() {
        return ReflectCall.getStaticFieldValue(Consts.class, "TWIN_PRIME");
    }

    public static double PLASTIC() {
        return ReflectCall.getStaticFieldValue(Consts.class, "PLASTIC");
    }

    public static double ANGLE_30() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_30");
    }

    public static double ANGLE_45() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_45");
    }

    public static double ANGLE_60() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_60");
    }

    public static double ANGLE_90() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_90");
    }

    public static double ANGLE_180() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_180");
    }

    public static double ANGLE_270() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_270");
    }

    public static double ANGLE_360() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ANGLE_360");
    }

    public static double POSITIVE_INFINITY() {
        return ReflectCall.getStaticFieldValue(Consts.class, "POSITIVE_INFINITY");
    }

    public static double NEGATIVE_INFINITY() {
        return ReflectCall.getStaticFieldValue(Consts.class, "NEGATIVE_INFINITY");
    }

    public static double NaN() {
        return ReflectCall.getStaticFieldValue(Consts.class, "NaN");
    }

    public static double MAX_VALUE() {
        return ReflectCall.getStaticFieldValue(Consts.class, "MAX_VALUE");
    }

    public static double MIN_VALUE() {
        return ReflectCall.getStaticFieldValue(Consts.class, "MIN_VALUE");
    }

    public static double EPSILON() {
        return ReflectCall.getStaticFieldValue(Consts.class, "EPSILON");
    }

    public static double HALF() {
        return ReflectCall.getStaticFieldValue(Consts.class, "HALF");
    }

    public static double QUARTER() {
        return ReflectCall.getStaticFieldValue(Consts.class, "QUARTER");
    }

    public static double TENTH() {
        return ReflectCall.getStaticFieldValue(Consts.class, "TENTH");
    }

    public static double HUNDREDTH() {
        return ReflectCall.getStaticFieldValue(Consts.class, "HUNDREDTH");
    }

    public static double THOUSANDTH() {
        return ReflectCall.getStaticFieldValue(Consts.class, "THOUSANDTH");
    }

    public static int ZERO() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ZERO");
    }

    public static int ONE() {
        return ReflectCall.getStaticFieldValue(Consts.class, "ONE");
    }

    public static int TWO() {
        return ReflectCall.getStaticFieldValue(Consts.class, "TWO");
    }

    public static int TEN() {
        return ReflectCall.getStaticFieldValue(Consts.class, "TEN");
    }

    public static int HUNDRED() {
        return ReflectCall.getStaticFieldValue(Consts.class, "HUNDRED");
    }

    public static int THOUSAND() {
        return ReflectCall.getStaticFieldValue(Consts.class, "THOUSAND");
    }

    public static long FACT_10() {
        return ReflectCall.getStaticFieldValue(Consts.class, "FACT_10");
    }

    public static long FACT_20() {
        return ReflectCall.getStaticFieldValue(Consts.class, "FACT_20");
    }

    public static void main(String[] args) {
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
