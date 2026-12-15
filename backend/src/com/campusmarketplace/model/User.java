package com.campusmarketplace.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** A student or an admin. */
public class User extends BaseEntity {

    private String name;
    private final String email;
    private final String password;
    private String phone;
    private String department;
    private String year;
    private String mode;       // "buyer" or "seller"
    private String bio;
    private final String role; // "user" or "admin"
    private boolean blocked;

    public User(String id, String name, String email, String password, String phone,
                String department, String year, String mode, String bio, String role, boolean blocked) {
        super(id);
        this.name = name;
        this.email = email;
        this.password = password;
        this.phone = phone;
        this.department = department;
        this.year = year;
        this.mode = mode;
        this.bio = bio;
        this.role = role;
        this.blocked = blocked;
    }

    /** There is no getPassword(). Other classes can only check it. */
    public boolean checkPassword(String attempt) {
        return password.equals(attempt);
    }

    public String getEmail() { return email; }
    public boolean isBlocked() { return blocked; }

    public void setName(String name) { this.name = name; }
    public void setPhone(String phone) { this.phone = phone; }
    public void setDepartment(String department) { this.department = department; }
    public void setYear(String year) { this.year = year; }
    public void setMode(String mode) { this.mode = mode; }
    public void setBio(String bio) { this.bio = bio; }
    public void toggleBlocked() { blocked = !blocked; }

    /** Values for the users table, in the same order as its columns. */
    public Object[] toRow() {
        return new Object[] {getId(), name, email, password, phone, department, year, mode, bio, role, blocked};
    }

    /** The password is not added here, so it is never sent to the browser. */
    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", getId());
        map.put("name", name);
        map.put("email", email);
        map.put("phone", phone);
        map.put("department", department);
        map.put("year", year);
        map.put("mode", mode);
        map.put("bio", bio);
        map.put("role", role);
        map.put("isBlocked", blocked);
        return map;
    }
}
