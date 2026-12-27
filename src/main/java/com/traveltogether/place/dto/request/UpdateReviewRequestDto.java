package com.traveltogether.place.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.validation.NoProfanity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateReviewRequestDto(@Size(max = 255) @NotBlank @NoProfanity String content,
                                     @JsonProperty("review_chip_ids") List<@NotNull Long> reviewChipIds)  {

}
