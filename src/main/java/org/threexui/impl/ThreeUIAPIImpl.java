package org.threexui.impl;

import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.NotNull;
import org.threexui.entity.api.*;
import org.threexui.entity.api.request.*;
import org.threexui.entity.api.response.*;
import org.threexui.entity.api.response.BulkAdjustResponse.BulkAdjustData;
import org.threexui.entity.api.response.NodeTestResponse.NodeTestData;
import org.threexui.entity.exceptions.ThreeUIException;
import org.threexui.entity.exceptions.UnsuccessfulHttpException;
import org.threexui.utils.JsonUtil;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class ThreeUIAPIImpl implements ThreeUIAPI {

    private static final OkHttpClient CLIENT = new OkHttpClient();
    private static final MediaType MEDIA_TYPE_JSON = MediaType.get("application/json");

    private final String host;
    private final String token;
    private final boolean devMode;

    protected ThreeUIAPIImpl(String token, boolean devMode, String host) {
        this.token = token;
        this.host = host;
        this.devMode = devMode;
    }

    private void logInfo(String message, Object... args) {
        if (devMode) log.info(message, args);
    }

    private void logDebug(String message, Object... args) {
        if (devMode) log.debug(message, args);
    }

    private void logError(String message, Object... args) {
        log.error(message, args);
    }

    @Override
    public Boolean addClient(@NotNull Client client) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        StatusResponse createClient = parseResponse(StatusResponse.class, new ClientCreateRequest(host, client));
        return createClient.isSuccess();
    }

    @Override
    public List<ClientTraffics> getClients() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return getClientsList();
    }

    @Override
    public Boolean resetAllTraffics() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new ResetAllClientsTrafficsRequest(host)).isSuccess();
    }

    @Override
    public Boolean resetClientTraffic(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        StatusResponse resetRequest = parseResponse(StatusResponse.class, new ResetClientTrafficRequest(host, email));
        return resetRequest.isSuccess();
    }

    @Override
    public File getBackUpFile() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        BackupResponse backupResponse = parseFileResponse(new Backup(host));
        return backupResponse.getFile();
    }

    @Override
    public Boolean deleteClient(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return deleteClient(email, false);
    }

    @Override
    public Boolean deleteClient(@NotNull String email, boolean keepTraffic) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        StatusResponse deleteRequest = parseResponse(StatusResponse.class, new DeleteClientRequest(host, email, keepTraffic));
        return deleteRequest.isSuccess();
    }

    @Override
    public List<ClientTraffics> getClientsList() throws IOException, UnsuccessfulHttpException, ThreeUIException {
        ClientListResponse clientResponse = parseResponse(ClientListResponse.class, new ClientListRequest(host));
        return clientResponse.getObj();
    }

    @Override
    public List<String> getOnline() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientsOnlineResponse.class, new OnlineClientsRequest(host)).getObj();
    }

    @Override
    public Boolean updateClient(@NotNull ClientSettings clientSettings) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return updateClient(Objects.requireNonNull(clientSettings.getEmail(), "email"), clientSettings);
    }

    @Override
    public Boolean updateClient(@NotNull String currentEmail, @NotNull ClientSettings clientSettings) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        ClientSnapshotResponse snapshot = parseResponse(ClientSnapshotResponse.class, new ClientByEmailRequest(host, currentEmail));
        JsonObject snapshotData = snapshot.getObj() != null && snapshot.getObj().isJsonObject() ? snapshot.getObj().getAsJsonObject() : null;

        if (snapshotData == null || !snapshotData.has("client") || !snapshotData.get("client").isJsonObject()) {
            throw new ThreeUIException("Missing client data for update");
        }

        JsonObject payload = snapshotData.getAsJsonObject("client").deepCopy();
        // The record ID is numeric; the update endpoint expects the protocol UUID as id.
        payload.remove("id");
        JsonElement uuid = payload.remove("uuid");

        if (uuid != null && !uuid.isJsonNull()) {
            payload.add("id", uuid);
        }

        JsonObject changes = JsonParser.parseString(clientSettings.toJson()).getAsJsonObject();
        changes.entrySet().forEach(entry -> payload.add(entry.getKey(), entry.getValue()));
        APIRequestData data = new APIRequestData() {
            @Override
            public String toJson() {
                return payload.toString();
            }
        };
        StatusResponse result = parseResponse(StatusResponse.class, new ClientUpdateRequest(host, data, currentEmail));

        return result.isSuccess();
    }

    @Override
    public SetClientsEnableResponse.EnableResult setClientsEnable(@NotNull List<String> emails, boolean enable) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        SetClientsEnableResponse response = parseResponse(SetClientsEnableResponse.class, new SetClientsEnableRequest(host, emails, enable));

        if (response.getObj() == null) {
            throw new ThreeUIException("Missing client enable result");
        }

        return response.getObj();
    }

    @Override
    public Boolean setClientEnable(@NotNull String email, boolean enable) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        SetClientsEnableResponse.EnableResult result = setClientsEnable(List.of(email), enable);


        if (!result.getSkipped().isEmpty()) {
            String reason = result.getSkipped().getFirst().getReason();
            throw new ThreeUIException("Client enable state was not applied: " + reason);
        }

        return true;
    }

    @Override
    public StatusPanel getStatus() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        StatusPanelResponse statusPanelResponse = parseResponse(StatusPanelResponse.class, new StatusRequest(host));
        return statusPanelResponse.getObj();
    }

    @Override
    public List<Inbound> getInbounds() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(InboundResponse.class, new InboundRequest(host)).getObj();
    }

    @Override
    public String getCsrfToken() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StringObjectResponse.class, new CsrfTokenRequest(host)).getObj();
    }

    @Override
    public Boolean login(@NotNull String username, @NotNull String password, String twoFactorCode) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new LoginRequest(host, username, password, twoFactorCode)).isSuccess();
    }

    @Override
    public Boolean logout() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new LogoutRequest(host)).isSuccess();
    }

    @Override
    public Boolean getTwoFactorEnable() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(TwoFactorResponse.class, new GetTwoFactorEnableRequest(host)).getObj();
    }

    @Override
    public List<Inbound> getInboundsSlim() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(InboundResponse.class, new InboundsSlimRequest(host)).getObj();
    }

    @Override
    public List<InboundOption> getInboundsOptions() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(InboundsOptionsResponse.class, new InboundsOptionsRequest(host)).getObj();
    }

    @Override
    public Inbound getInboundById(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(InboundGetResponse.class, new InboundByIdRequest(host, id)).getObj();
    }

    @Override
    public Boolean setInboundEnable(int id, boolean enable) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new SetInboundEnableRequest(host, id, enable)).isSuccess();
    }

    @Override
    public Boolean resetAllInboundsTraffics() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new ResetAllInboundsTrafficsRequest(host)).isSuccess();
    }

    @Override
    public Boolean attachClient(@NotNull String email, @NotNull List<Integer> inboundIds) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new AttachClientRequest(host, email, inboundIds)).isSuccess();
    }

    @Override
    public Boolean detachClient(@NotNull String email, @NotNull List<Integer> inboundIds) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new DetachClientRequest(host, email, inboundIds)).isSuccess();
    }

    @Override
    public Integer delDepletedClients() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(DelDepletedResponse.class, new DelDepletedClientsRequest(host)).getObj().getDeleted();
    }

    @Override
    public BulkAdjustData bulkAdjustClients(@NotNull List<String> emails, int addDays, long addBytes) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(BulkAdjustResponse.class, new BulkAdjustClientsRequest(host, emails, addDays, addBytes)).getObj();
    }

    @Override
    public Boolean clearClientIps(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new ClearClientIpsRequest(host, email)).isSuccess();
    }

    @Override
    public Map<String, Long> getClientLastOnline() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientLastOnlineResponse.class, new ClientLastOnlineRequest(host)).getObj();
    }

    @Override
    public List<String> getSubLinks(@NotNull String subId) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientLinksResponse.class, new GetSubLinksRequest(host, subId)).getObj();
    }

    @Override
    public List<String> getClientLinks(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientLinksResponse.class, new GetClientLinksRequest(host, email)).getObj();
    }

    @Override
    public Boolean addInbound(@NotNull Inbound inbound) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new AddInboundRequest(host, inbound)).isSuccess();
    }

    @Override
    public Boolean deleteInbound(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new DeleteInboundRequest(host, id)).isSuccess();
    }

    @Override
    public Boolean updateInbound(int id, @NotNull Inbound inbound) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new UpdateInboundRequest(host, id, inbound)).isSuccess();
    }

    @Override
    public Boolean resetInboundTraffic(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new ResetInboundTrafficRequest(host, id)).isSuccess();
    }

    @Override
    public List<Node> getNodes() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(NodeListResponse.class, new NodeListRequest(host)).getObj();
    }

    @Override
    public Node getNodeById(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(NodeResponse.class, new NodeByIdRequest(host, id)).getObj();
    }

    @Override
    public Boolean addNode(@NotNull Node node) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new AddNodeRequest(host, node)).isSuccess();
    }

    @Override
    public Boolean updateNode(int id, @NotNull Node node) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new UpdateNodeRequest(host, id, node)).isSuccess();
    }

    @Override
    public Boolean deleteNode(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new DeleteNodeRequest(host, id)).isSuccess();
    }

    @Override
    public Boolean setNodeEnable(int id, boolean enable) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new SetNodeEnableRequest(host, id, enable)).isSuccess();
    }

    @Override
    public NodeTestData testNode(@NotNull Node node) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(NodeTestResponse.class, new TestNodeRequest(host, node)).getObj();
    }

    @Override
    public Boolean probeNode(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new ProbeNodeRequest(host, id)).isSuccess();
    }

    @Override
    public List<InboundFallback> getInboundFallbacks(int id) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(InboundFallbacksResponse.class, new GetInboundFallbacksRequest(host, id)).getObj();
    }

    @Override
    public Boolean updateInboundFallbacks(int id, @NotNull List<InboundFallback> fallbacks) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusResponse.class, new UpdateInboundFallbacksRequest(host, id, fallbacks)).isSuccess();
    }

    @Override
    public ClientGetByEmail getClientByEmail(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientGetByEmailResponse.class, new ClientByEmailRequest(host, email)).getObj();
    }

    @Override
    public ClientTraffics getClientTrafficByEmail(@NotNull String email) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientTrafficResponse.class, new ClientTrafficByEmailRequest(host, email)).getObj();
    }

    @Override
    public ClientsPaged getClientsPaged(@NotNull Map<String, String> queryParams) throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(ClientsPagedResponse.class, new ClientListPagesRequest(host, queryParams)).getObj();
    }

    @Override
    public StatusPanel getServerStatus() throws UnsuccessfulHttpException, ThreeUIException, IOException {
        return parseResponse(StatusPanelResponse.class, new ServerStatusRequest(host)).getObj();
    }

    private BackupResponse parseFileResponse(@NotNull APIRequest apiRequest) throws IOException, UnsuccessfulHttpException, ThreeUIException {
        String url = apiRequest.getUrl();

        logInfo("Downloading backup. url={}", url);

        Request.Builder requestBuilder = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer " + token);

        if (apiRequest.getRequestMethod() == APIRequest.RequestMethod.GET) {
            requestBuilder.get();
        }

        Request request = requestBuilder.build();
        long start = System.currentTimeMillis();

        try (Response response = CLIENT.newCall(request).execute()) {
            long duration = System.currentTimeMillis() - start;

            if (response.isSuccessful()) {
                ResponseBody body = response.body();

                byte[] header = response.peekBody(16).bytes();
                byte[] sqliteHeader = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
                byte[] postgresHeader = "PGDMP".getBytes(StandardCharsets.US_ASCII);
                boolean sqlite = Arrays.equals(header, sqliteHeader);
                boolean postgres = header.length >= postgresHeader.length
                        && Arrays.equals(Arrays.copyOf(header, postgresHeader.length), postgresHeader);
                if (!sqlite && !postgres) {
                    String errorBody = response.peekBody(65536).string();
                    String message = "Invalid backup: expected SQLite database or PostgreSQL archive";
                    try {
                        StatusResponse error = JsonUtil.fromJson(errorBody, StatusResponse.class);
                        if (error != null && error.getMessage() != null) {
                            message = error.getMessage();
                        }
                    } catch (RuntimeException ignored) {
                        // HTML, empty and malformed responses are not valid database backups.
                    }
                    throw new ThreeUIException(message);
                }

                Path outputPath = Files.createTempFile("3x-ui-backup-", sqlite ? ".db" : ".dump");

                try (InputStream inputStream = body.byteStream();
                     OutputStream outputStream = Files.newOutputStream(outputPath)) {
                    inputStream.transferTo(outputStream);
                } catch (IOException | RuntimeException e) {
                    try {
                        Files.deleteIfExists(outputPath);
                    } catch (IOException cleanupError) {
                        e.addSuppressed(cleanupError);
                    }
                    throw e;
                }

                File outputFile = outputPath.toFile();
                logInfo("Backup downloaded. file={} sizeBytes={} durationMs={}", outputFile.getAbsolutePath(), outputFile.length(), duration);

                return new BackupResponse(outputFile);
            } else {
                logError("Backup request failed. url={} status={} message={} durationMs={}",
                        url,
                        response.code(),
                        response.message(),
                        duration);

                throw new UnsuccessfulHttpException(response.code(), response.message());
            }
        }
    }

    private <T extends ApiResponse> T parseResponse(Class<T> tClass, @NotNull APIRequest apiRequest) throws IOException, UnsuccessfulHttpException, ThreeUIException {
        String url = apiRequest.getUrl();
        APIRequest.RequestMethod method = apiRequest.getRequestMethod();

        String payload = apiRequest.getData() != null ? apiRequest.getData().toJson() : "{}";
        // Request bodies can contain API tokens, passwords, UUIDs and client credentials.
        logDebug("API request start. method={} url={}", method, url);

        Request.Builder requestBuilder = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer " + token);

        if (method == APIRequest.RequestMethod.GET) {
            requestBuilder.get();
        } else if (method == APIRequest.RequestMethod.POST) {
            requestBuilder.post(RequestBody.create(payload, MEDIA_TYPE_JSON));
        }

        Request request = requestBuilder.build();
        long start = System.currentTimeMillis();

        try (Response response = CLIENT.newCall(request).execute()) {
            long duration = System.currentTimeMillis() - start;

            if (response.isSuccessful()) {
                String responseBody = Objects.requireNonNull(response.body()).string();

                logInfo("API request success. method={} url={} status={} durationMs={}",
                        method,
                        url,
                        response.code(),
                        duration);

                T result = JsonUtil.fromJson(responseBody, tClass);
                if (!result.isSuccess()) {
                    throw new ThreeUIException(result.getMessage());
                }
                return result;
            } else {
                logError("API request failed. method={} url={} status={} message={} durationMs={}",
                        method,
                        url,
                        response.code(),
                        duration);

                throw new UnsuccessfulHttpException(response.code(), response.message());
            }
        }
    }
}
