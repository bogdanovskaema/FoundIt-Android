package com.example.foundit;

public class Item {

    long id;
    long userId;

    String name;
    String description;
    String type;
    String location;
    String imageUri;
    String phone;

    public Item(long id, long userId, String name,
                String description, String type,
                String location, String imageUri,
                String phone) {

        this.id = id;
        this.userId = userId;
        this.name = name;
        this.description = description;
        this.type = type;
        this.location = location;
        this.imageUri = imageUri;
        this.phone = phone;
    }
}
