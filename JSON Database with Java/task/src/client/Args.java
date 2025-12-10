package client;

import com.beust.jcommander.Parameter;

public class Args {
    @Parameter(names={"--type", "-t"})
    private String type;
    @Parameter(names={"--key", "-k"})
    private String key;
    @Parameter(names={"--value", "-v"})
    private String value;
    @Parameter(names={"--in", "-in"})
    private String in;

    public String getType() {
        return type;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public String getIn() {
        return in;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public void setIn(String in) {
        this.in = in;
    }
}
