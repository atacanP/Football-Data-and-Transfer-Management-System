package com.transfermarkt.controller;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Component("pageUrl")
public class PageUrlHelper {

    public String withPage(int targetPage) {
        return withPage("page", targetPage);
    }

    public String withPage(String pageParam, int targetPage) {
        return ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam(pageParam, targetPage)
                .build()
                .toUriString();
    }

    public String withSize(int targetSize) {
        return withSize("page", "size", targetSize);
    }

    public String withSize(String pageParam, String sizeParam, int targetSize) {
        return ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam(sizeParam, targetSize)
                .replaceQueryParam(pageParam, 1)
                .build()
                .toUriString();
    }
}
