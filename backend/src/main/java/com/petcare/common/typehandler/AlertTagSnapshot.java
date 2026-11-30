package com.petcare.common.typehandler;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AlertTagSnapshot {

    private String tagName;
    private String severity;
    private String description;
}
