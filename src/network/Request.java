package network;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Requête sérialisable envoyée par le client vers le serveur.
 */
public class Request implements Serializable {
    private static final long serialVersionUID = 1L;

    private RequestType type;
    private Object payload;
    private Map<String, String> params;

    public Request() {
        this.params = new HashMap<>();
    }

    public Request(RequestType type) {
        this.type = type;
        this.params = new HashMap<>();
    }

    public Request(RequestType type, Object payload) {
        this.type = type;
        this.payload = payload;
        this.params = new HashMap<>();
    }

    public RequestType getType() {
        return type;
    }

    public void setType(RequestType type) {
        this.type = type;
    }

    public Object getPayload() {
        return payload;
    }

    public void setPayload(Object payload) {
        this.payload = payload;
    }

    public Map<String, String> getParams() {
        return params;
    }

    public void setParams(Map<String, String> params) {
        this.params = params != null ? params : new HashMap<>();
    }

    public Request withParam(String key, String value) {
        this.params.put(key, value);
        return this;
    }

    public String getParam(String key) {
        return params != null ? params.get(key) : null;
    }
}
