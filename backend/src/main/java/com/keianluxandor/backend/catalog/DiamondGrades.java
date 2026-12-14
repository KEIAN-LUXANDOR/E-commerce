package com.keianluxandor.backend.catalog;

// All grade values a diamond can have. These must match the CHECK lists in V9 and V20.
public class DiamondGrades {

    private DiamondGrades() {
    }

    public enum Origin { NATURAL, LAB_GROWN }

    public enum Shape { ROUND, CUSHION, EMERALD, PEAR, ASSCHER, PRINCESS, OVAL, HEART, MARQUISE, RADIANT }

    // White diamonds: D to M, then the lower ranges (written "W-X" on certificates, stored "W_X")
    public enum Color { D, E, F, G, H, I, J, K, L, M, N, O_P, Q_R, S_T, U_V, W_X, Y_Z }

    // WHITE = has a colour grade (D, E, F...). FANCY = has a fancy colour (yellow, pink...) instead.
    public enum ColorType { WHITE, FANCY }

    // The main colour of a fancy-colour diamond
    public enum FancyColor { YELLOW, PINK, BLUE, GREEN, ORANGE, RED, PURPLE, VIOLET, BROWN, GRAY, BLACK, WHITE }

    // How strong the fancy colour is, weakest to strongest
    public enum FancyIntensity { FAINT, VERY_LIGHT, LIGHT, FANCY_LIGHT, FANCY, FANCY_INTENSE, FANCY_VIVID, FANCY_DEEP, FANCY_DARK }

    public enum Clarity { FL, IF, VVS1, VVS2, VS1, VS2, SI1, SI2, I1, I2, I3 }

    public enum Cut { IDEAL, EXCELLENT, VERY_GOOD, GOOD, FAIR }

    // Used for both polish and symmetry
    public enum Finish { EXCELLENT, VERY_GOOD, GOOD, FAIR }

    public enum Fluorescence { NONE, FAINT, MEDIUM, STRONG, VERY_STRONG }

    public enum Lab { GIA, IGI, HRD }
}