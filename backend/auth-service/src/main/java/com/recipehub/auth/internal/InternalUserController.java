package com.recipehub.auth.internal;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final InternalUserService internalUserService;

    public InternalUserController(InternalUserService internalUserService) {
        this.internalUserService = internalUserService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public InternalUsersResponse findUsers(@RequestParam("ids") String ids) {
        return internalUserService.findSummaries(ids);
    }
}
