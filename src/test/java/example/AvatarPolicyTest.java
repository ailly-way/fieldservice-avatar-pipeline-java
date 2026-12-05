package example;

public final class AvatarPolicyTest {
    public static void main(String[] args) {
        require(AvatarPolicy.decide(640, 480) == AvatarPolicy.Decision.PROCESS, "landscape photo must be processed");
        require(AvatarPolicy.decide(256, 256) == AvatarPolicy.Decision.KEEP, "canonical avatar must be kept");
        System.out.println("avatar policy: PASS");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
