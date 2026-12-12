package cl.minimarket.pos.bff.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfileDto(
        Long id,
        String email,
        String username,
        String fullName,
        String role,
        Boolean active
) {
}
