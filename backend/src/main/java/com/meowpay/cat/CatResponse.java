package com.meowpay.cat;

public record CatResponse(long id, String name, long balance) {

    static CatResponse from(Cat cat) {
        return new CatResponse(cat.getId(), cat.getName(), cat.getBalance());
    }
}
