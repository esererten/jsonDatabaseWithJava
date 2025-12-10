package client;

import com.beust.jcommander.JCommander;
import com.google.gson.Gson;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Scanner;

public class Main {
    private static final String SERVER_ADDRESS = "127.0.0.1";
    private static final int SERVER_PORT = 5000;

    public static void main(String[] argv) {
        // via the command line, get arguments from the user
        Args args = new Args();
        JCommander.newBuilder()
                .addObject(args)
                .build()
                .parse(argv);

        // connect to the server
        try (Socket socket = new Socket(SERVER_ADDRESS, SERVER_PORT);
             DataInputStream input = new DataInputStream(socket.getInputStream());
             DataOutputStream output = new DataOutputStream(socket.getOutputStream())
        ) {
            // print the start message
            System.out.println("Client started!");

            // create the request
            String jsonRequest;
            if (args.getIn() != null) {
                // read the request from the file, set the json-formatted text as the request
                String path =  System.getProperty("user.dir") + "\\src\\client\\data\\" + args.getIn();


                try (Scanner scanner = new Scanner(new File(path))) {
                    jsonRequest = scanner.nextLine();
                }
            } else {
                // construct the request using a LinkedHashMap
                Map<String, String> request = new LinkedHashMap<>();
                request.put("type", args.getType());
                request.put("key", args.getKey());
                request.put("value", args.getValue());

                // convert the map to the json format
                jsonRequest = new Gson().toJson(request);
            }

            // send the request
            output.writeUTF(jsonRequest);
            System.out.println("Sent: " + jsonRequest);

            // print the response
            String response = input.readUTF();
            System.out.println("Received: " + response);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
