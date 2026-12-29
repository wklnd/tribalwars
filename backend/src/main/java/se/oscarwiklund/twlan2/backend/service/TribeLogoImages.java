package se.oscarwiklund.twlan2.backend.service;

public final class TribeLogoImages {
    public static final int MAX_BYTES = UploadedImages.MAX_BYTES;
    public static final int MAX_WIDTH = 300;
    public static final int MAX_HEIGHT = 200;

    private TribeLogoImages() {}

    public static byte[] validatedPng(byte[] input) {
        return UploadedImages.validatedPng(input, MAX_WIDTH, MAX_HEIGHT, "logo");
    }
}
