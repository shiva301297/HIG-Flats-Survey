package in.home.tvlauncher;

final class Channel {
    String name;
    String localName;
    /** Digits as typed on the Airtel remote. A channel without a number is not shown. */
    String number;

    Channel(String name, String localName, String number) {
        this.name = name;
        this.localName = localName;
        this.number = number;
    }
}
