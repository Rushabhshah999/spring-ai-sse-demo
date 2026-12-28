package com.example.spring_ai_chat_boat_demo;


import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class AllowanceTools {

    private final JdbcTemplate jdbcTemplate;

    public AllowanceTools(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Tool(description = "Look up an employee's used remote work days and remaining travel budget from the database by employee name.")
    public Map<String, Object> getEmployeeAllowance(
            @ToolParam(description = "The employee's first name, e.g. Ru or Sarah") String employeeName) {
        var rows = jdbcTemplate.queryForList(
                "SELECT employee_name, remote_days_used, travel_budget_eur FROM employee_allowance WHERE LOWER(employee_name) = LOWER(?)",
                employeeName
        );
        if (rows.isEmpty()) {
            return Map.of("error", "No employee record found for " + employeeName);
        }
        return rows.get(0);
    }
}
