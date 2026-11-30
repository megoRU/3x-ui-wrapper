package org.threexui.entity.api.request;

public class ClientListRequest extends APIRequest {

    public ClientListRequest(String host) {
        super(pathUrl(host, "panel/api/clients/list"), RequestMethod.GET);
    }
}