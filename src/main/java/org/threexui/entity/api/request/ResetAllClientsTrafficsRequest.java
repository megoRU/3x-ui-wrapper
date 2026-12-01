package org.threexui.entity.api.request;

public class ResetAllClientsTrafficsRequest extends APIRequest {

    public ResetAllClientsTrafficsRequest(String host) {
        super(pathUrl(host, "panel/api/clients/resetAllTraffics"), RequestMethod.POST);
    }
}