package com.recipehub.auth.internal;

import java.util.List;

public record InternalUsersResponse(List<InternalUserSummary> users) {
}
