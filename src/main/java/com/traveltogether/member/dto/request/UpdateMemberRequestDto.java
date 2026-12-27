package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.validation.NoProfanity;
import com.traveltogether.member.enums.Bank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import org.springframework.util.StringUtils;

public record UpdateMemberRequestDto(@JsonProperty("nickname") @Size(max = 20) @Pattern(regexp = ".*\\S.*", message = "닉네임을 입력해 주세요.") @NoProfanity String nickname,
                                     @JsonProperty("member_name") @Size(max = 20) String memberName,
                                     @JsonProperty("bank_code") String bankCode,
                                     @JsonProperty("account_num") @Size(max = 30) @Pattern(regexp = "[0-9]*", message = "계좌번호는 숫자만 입력해 주세요.") String accountNum) {

    // 빈 문자열이나 공백은 입력하지 않은 것(null)으로 맞춘다
    public UpdateMemberRequestDto {
        memberName = StringUtils.hasText(memberName) ? memberName : null;
        bankCode = StringUtils.hasText(bankCode) ? bankCode : null;
        accountNum = StringUtils.hasText(accountNum) ? accountNum : null;
    }

    @AssertTrue(message = "이름, 은행코드, 계좌번호는 함께 입력해야 합니다.")
    public boolean isAccountPairValid() {
        return (memberName == null) == (accountNum == null) && (bankCode == null) == (accountNum == null);
    }

    @AssertTrue(message = "지원하지 않는 은행입니다.")
    public boolean isBankCodeSupported() {
        return bankCode == null
            || Arrays.stream(Bank.values()).anyMatch(bank -> bank.getCode().equals(bankCode));
    }
}
