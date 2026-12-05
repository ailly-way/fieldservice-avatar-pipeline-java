package example;

public final class AvatarPolicy {
    private AvatarPolicy() {}

    public enum Decision { KEEP, PROCESS }

    public static Decision decide(int width, int height) {
        return width == 256 && height == 256 ? Decision.KEEP : Decision.PROCESS;
    }
}
