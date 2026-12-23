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
package org.xbmc.kore.jsonrpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;


/**
 * Any Kodi JSON-RPC call, built from its method name and parameters, with the raw "result" node as the result.
 * For the library calls Kore needs where a typed class per method would just be boilerplate.
 */
public final class GenericApiMethod extends ApiMethod<JsonNode> {
    private final String name;

    public GenericApiMethod(String name) {
        super();
        this.name = name;
        // ApiMethod's constructor asked getMethodName() before the name was set
        jsonRequest.put(METHOD_NODE, name);
    }

    @Override
    public String getMethodName() { return name; }

    public GenericApiMethod param(String key, String value) {
        if (value != null) getParametersNode().put(key, value);
        return this;
    }

    public GenericApiMethod param(String key, int value) {
        getParametersNode().put(key, value);
        return this;
    }

    public GenericApiMethod param(String key, boolean value) {
        getParametersNode().put(key, value);
        return this;
    }

    public GenericApiMethod param(String key, JsonNode value) {
        if (value != null) getParametersNode().set(key, value);
        return this;
    }

    /** A string array parameter (e.g. "properties") */
    public GenericApiMethod params(String key, String... values) {
        ArrayNode array = objectMapper.createArrayNode();
        for (String v : values) array.add(v);
        getParametersNode().set(key, array);
        return this;
    }

    /** An empty object, for building nested parameters (art maps, item ids) */
    public static ObjectNode object() {
        return objectMapper.createObjectNode();
    }

    public static ArrayNode array() {
        return objectMapper.createArrayNode();
    }

    @Override
    public JsonNode resultFromJson(ObjectNode jsonObject) throws ApiException {
        JsonNode result = jsonObject.get(RESULT_NODE);
        return result == null ? MissingNode.getInstance() : result;
    }
}
