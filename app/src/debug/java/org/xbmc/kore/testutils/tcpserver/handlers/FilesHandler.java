/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.xbmc.kore.testutils.tcpserver.handlers;

import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.testutils.tcpserver.handlers.jsonrpc.JsonResponse;
import org.xbmc.kore.utils.LogUtils;

import java.io.IOException;
import java.util.ArrayList;

/**
 * Simulates the Files.GetSources JSON-RPC method, returning the same sources for every media type
 */
public class FilesHandler extends ConnectionHandler {
    private static final String TAG = LogUtils.makeLogTag(FilesHandler.class);

    public static final String GET_SOURCES = "Files.GetSources";

    private static final String SOURCES = "{\"result\": {\"limits\": {\"start\": 0, \"end\": 3, \"total\": 3}, " +
                                          "\"sources\": [" +
                                          "{\"label\": \"Movies\", \"file\": \"/storage/movies/\"}," +
                                          "{\"label\": \"TV Shows\", \"file\": \"/storage/tvshows/\"}," +
                                          "{\"label\": \"Network share\", \"file\": \"smb://nas/media/\"}]}}";

    @Override
    public String[] getType() {
        return new String[]{GET_SOURCES};
    }

    @Override
    public ArrayList<JsonResponse> createResponse(String method, ObjectNode jsonRequest) {
        ArrayList<JsonResponse> jsonResponses = new ArrayList<>();
        if (GET_SOURCES.equals(method)) {
            try {
                jsonResponses.add(new GetSources(jsonRequest.get("id").asInt(-1)));
            } catch (IOException e) {
                LogUtils.LOGW(TAG, "Error creating GetSources response: " + e.getMessage());
            }
        }
        return jsonResponses;
    }

    private static class GetSources extends JsonResponse {
        GetSources(int id) throws IOException {
            super(id, SOURCES);
        }
    }
}
