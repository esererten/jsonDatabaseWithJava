package server;

import com.google.gson.*;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

public class Main {
    private static final int PORT = 5000;
    private static final String FILEPATH = System.getProperty("user.dir") + "\\src\\server\\data\\db.json";

    public static void main(String[] args) {
        // create a ServerSocket to accept requests
        try (ServerSocket server = new ServerSocket(PORT)) {
            System.out.println("Server started!");

            // create the database file if it does not yet exist
            Path path = Path.of(FILEPATH);
            if (!Files.exists(path)) {
                try {
                    Files.createFile(path);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }

            // initialize lock objects
            ReadWriteLock lock = new ReentrantReadWriteLock();
            Lock readLock = lock.readLock();
            Lock writeLock = lock.writeLock();

            // create executors to handle requests from multiple clients
            ExecutorService executor = Executors.newFixedThreadPool(5);
            try {
                while (true) {
                    Socket socket = server.accept();
                    executor.submit(() -> {
                        try {
                            try (DataInputStream input = new DataInputStream(socket.getInputStream());
                                 DataOutputStream output = new DataOutputStream(socket.getOutputStream())
                            ) {
                                // get the request in json format but of type string
                                String request = input.readUTF();

                                JsonElement response = generateResponse(request, readLock, writeLock, server);
                                if (response.isJsonPrimitive()) {
                                    output.writeUTF(response.getAsString());
                                } else {
                                    output.writeUTF(response.toString());
                                }
                            } catch (IOException e) {
                                throw new RuntimeException();
                            }
                        } catch (Exception e) {
                            throw new RuntimeException();
                        }
                    });
                }
            } catch (SocketException e) {
                // the exit command was sent and the server will close
            } catch (IOException e) {
                throw new RuntimeException(e);
            } finally {
                // the executor needs to be shutdown
                executor.shutdown();
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static JsonObject generateResponse(String request, Lock readLock, Lock writeLock, ServerSocket server) {
        // initialize the database object
        JsonObject database;

        // initialize the response
        JsonObject resp = new JsonObject();

        // path to the database
        Path path = Path.of(FILEPATH);

        // get the arguments from the request
        // type
        String type;

        // key and value
        JsonElement value = null;
        List<String> keyList = new ArrayList<>();
        try {
            JsonObject element = JsonParser.parseString(request).getAsJsonObject();

            type = element.get("type").getAsString();

            // key and value relevant only for set, get, and delete commands
            if (Set.of("set", "get", "delete").contains(type)) {
                if (element.get("key").isJsonPrimitive()) {
                    keyList.add(element.get("key").getAsString());
                } else {
                    String[] keys = new Gson().fromJson(element.get("key"), String[].class);
                    keyList = Arrays.stream(keys)
                            .collect(Collectors.toCollection(ArrayList::new));
                }

                value = element.get("value");
            }
        } catch (JsonParseException | IllegalStateException e) {
            throw new JsonParseException("Invalid json.");
        }

        switch (type) {
            case "set":
                // lock the database for changes
                writeLock.lock();

                // read the database
                try {
                    database = readDatabase(path);
                } catch (IOException e) {
                    throw new RuntimeException("Cannot read the database at:" + path);
                }

                if (setAction(database, keyList, value)) {
                    try {
                        if (database == null) {
                            resp.addProperty("response", "ERROR");
                        } else {
                            Files.writeString(path, new Gson().toJson(database));
                            resp.addProperty("response", "OK");
                        }
                    } catch (IOException e) {
                        throw new RuntimeException("Cannot write to the database at:" + path);
                    }
                } else {
                    resp.addProperty("response", "ERROR");
                }

                // unlock the database now that the changes have been made
                writeLock.unlock();
                break;
            case "get":
                // lock the database to read it
                readLock.lock();

                // read the database
                try {
                    database = readDatabase(path);
                } catch (IOException e) {
                    throw new RuntimeException("Cannot read the database at:" + path);
                }

                JsonElement getResult = getAction(database, keyList);

                if (getResult == null) {
                    resp.addProperty("response", "ERROR");
                    resp.addProperty("reason", "No such key");
                } else {
                    resp.addProperty("response", "OK");
                    resp.add("value", getResult);
                }

                // unlock the database
                readLock.unlock();
                break;
            case "delete":
                // lock the database for changes
                writeLock.lock();

                // read the database
                try {
                    database = readDatabase(path);
                } catch (IOException e) {
                    throw new RuntimeException("Cannot read the database at:" + path);
                }

                if (deleteAction(database, keyList)) {
                    try {
                        if (database == null) {
                            resp.addProperty("response", "ERROR");
                            resp.addProperty("reason", "Database does not exist");
                        } else {
                            Files.writeString(path, new Gson().toJson(database));
                            resp.addProperty("response", "OK");
                        }
                    } catch (IOException e) {
                        throw new RuntimeException("Cannot read the database at:" + path);
                    }
                } else {
                    resp.addProperty("response", "ERROR");
                    resp.addProperty("reason", "No such key");
                }

                // unlock the database
                writeLock.unlock();
                break;
            case "exit":
                resp.addProperty("response", "OK");
                // close the socket
                try {
                    server.close();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                break;
            default:
                resp.addProperty("response", "ERROR");
                break;
        }

        // return the serialized response
        return resp;
    }

    private static JsonObject readDatabase(Path path) throws IOException {
        // read the database
        String databaseString = Files.readString(path);
        JsonObject database = new JsonObject();

        try {
            JsonElement element = JsonParser.parseString(databaseString);
            if (element.isJsonObject()) {
                // convert to json
                database = element.getAsJsonObject();
            }
        } catch (JsonParseException e) {
            // invalid json, override
            database = new JsonObject();
        }
        return database;
    }

    private static boolean setAction(JsonObject database, List<String> keys, JsonElement value) {
        // nothing to do
        if (keys.isEmpty()) {
            return false;
        }

        // terminal case
        if (keys.size() == 1) {
            database.add(keys.getFirst(), value);
            return true;
        }

        // at least two keys
        String k = keys.getFirst();
        keys.removeFirst();

        if (database.size() == 0 || !database.has(k)) {
            // add the key
            database.add(k, new JsonObject());
        }
        return setAction(database.getAsJsonObject(k), keys, value);
    }

    private static JsonElement getAction(JsonObject database, List<String> keys) {
        if (keys.isEmpty() || database.size() == 0) {
            return null;
        }

        String k = keys.removeFirst();

        if (!database.has(k)) {
            return null;
        }

        if (keys.isEmpty()) {
            return database.get(k);
        }

        return getAction(database.getAsJsonObject(k), keys);
    }

    private static boolean deleteAction(JsonObject database, List<String> keys) {
        // nothing to do
        if (keys.isEmpty()) {
            return false;
        }

        // terminal case
        if (keys.size() == 1) {
            String singleKey = keys.getFirst();
            if (database.has(singleKey)) {
                // add the key as a JsonNull
                database.add(keys.getFirst(), JsonNull.INSTANCE);
                return true;
            } else {
                return false;
            }
        }

        // at least two keys
        String k = keys.getFirst();
        keys.removeFirst();

        if (database.size() > 0 && database.has(k)) {
            // the key is found, call the function again with the new key
            return deleteAction(database.getAsJsonObject(k), keys);
        } else {
            return false;
        }
    }
}
