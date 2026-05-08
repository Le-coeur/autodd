package com.example.autodd.result;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class CalculateResult {

    public int rounds=0;
    public List<Integer> result = new ArrayList<>(); //
    public List<String> logs = new ArrayList<>(); //计算详细
}
