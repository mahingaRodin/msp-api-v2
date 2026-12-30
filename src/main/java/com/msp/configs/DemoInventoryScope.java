package com.msp.configs;

import com.msp.services.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DemoInventoryScope {
    private final Environment environment;
    private final UserService users;
    public boolean allowed(UUID branchId) throws Exception {
        if (!environment.acceptsProfiles(Profiles.of("demo"))) return false;
        var u = users.getCurrentUser();
        return u.getBranch()!=null && branchId.equals(u.getBranch().getId())
                && u.getTenantId()!=null && u.getTenantId().equals(u.getBranch().getTenantId());
    }
}
