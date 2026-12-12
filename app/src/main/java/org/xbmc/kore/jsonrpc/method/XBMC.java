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
package org.xbmc.kore.jsonrpc.method;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.xbmc.kore.jsonrpc.ApiException;
import org.xbmc.kore.jsonrpc.ApiMethod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * All JSON RPC methods in XBMC.*
 */
public class XBMC {

    /**
     * XBMC.GetInfoLabels: values of Kodi info labels, e.g. VideoPlayer.VideoCodec. Unknown labels come back empty
     */
    public static final class GetInfoLabels extends ApiMethod<Map<String, String>> {
        public static final String METHOD_NAME = "XBMC.GetInfoLabels";

        public GetInfoLabels(String... labels) {
            super();
            addParameterToRequest("labels", labels);
        }

        @Override
        public String getMethodName() { return METHOD_NAME; }

        @Override
        public Map<String, String> resultFromJson(ObjectNode jsonObject) throws ApiException {
            Map<String, String> result = new HashMap<>();
            JsonNode node = jsonObject.get(RESULT_NODE);
            if (node == null) return result;
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                result.put(field.getKey(), field.getValue().asText(""));
            }
            return result;
        }
    }

    /**
     * XBMC.GetInfoBooleans: values of Kodi boolean conditions, e.g. VideoPlayer.SubtitlesEnabled
     */
    public static final class GetInfoBooleans extends ApiMethod<Map<String, Boolean>> {
        public static final String METHOD_NAME = "XBMC.GetInfoBooleans";

        public GetInfoBooleans(String... booleans) {
            super();
            addParameterToRequest("booleans", booleans);
        }

        @Override
        public String getMethodName() { return METHOD_NAME; }

        @Override
        public Map<String, Boolean> resultFromJson(ObjectNode jsonObject) throws ApiException {
            Map<String, Boolean> result = new HashMap<>();
            JsonNode node = jsonObject.get(RESULT_NODE);
            if (node == null) return result;
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                result.put(field.getKey(), field.getValue().asBoolean(false));
            }
            return result;
        }
    }
}
