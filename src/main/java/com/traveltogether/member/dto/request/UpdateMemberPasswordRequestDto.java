package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UpdateMemberPasswordRequestDto(@JsonProperty("current_password") @NotBlank(message = "현재 비밀번호를 입력해 주세요.") String currentPassword,
                                             @JsonProperty("new_password") @NotNull @Pattern(regexp = "[!-~]{8,64}", message = "비밀번호는 공백 없는 8~64자로 입력해 주세요.") String newPassword) {
}
