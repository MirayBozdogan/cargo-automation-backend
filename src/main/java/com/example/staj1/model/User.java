package com.example.staj1.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Entity
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String name;
    private String surname;

    @Column(unique = true)
    private String email;

    private Integer age;

    @Column(unique = true)
    private String tc;

    @Column(unique = true)
    private String telNo;

    @JsonIgnore
    private String password;

    private String role = UserRole.USER.name();

    // Yeni kolon eklenirken mevcut hesapların da aktif kalmasını sağlar.
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    // Şifre değişince artar; JWT'deki sayı bununla eşleşmezse oturum reddedilir (bkz. JwtService).
    @JsonIgnore
    @Column(name = "token_version", nullable = false, columnDefinition = "integer default 0")
    private int tokenVersion = 0;

    // Varsayılan true: yönetici/personel hesapları ve V4 öncesi hesaplar doğrulanmış sayılır.
    // Yalnız kendi kaydını yapan müşteri ve e-postasını değiştiren kullanıcı false ile başlar.
    @Column(name = "email_verified", nullable = false, columnDefinition = "boolean default true")
    private boolean emailVerified = true;

    // Doğrulanmayı bekleyen yeni e-posta. Bağlantı açılınca email alanına taşınır.
    @JsonIgnore
    @Column(name = "pending_email")
    private String pendingEmail;

    @JsonIgnore
    @OneToMany(mappedBy = "user")
    private List<Address> addresses;


    public User() {
    }


    public User(String name, String surname, String email, Integer age,
                String tc, String telNo, String password, String role) {

        this.name = name;
        this.surname = surname;
        this.email = EmailAddress.normalize(email);
        this.age = age;
        this.tc = tc;
        this.telNo = telNo;
        this.password = password;
        this.role = UserRole.valueOf(role).name();
    }


    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }


    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }


    public String getSurname() {
        return surname;
    }

    public void setSurname(String surname) {
        this.surname = surname;
    }


    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = EmailAddress.normalize(email);
    }


    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }


    public String getTc() {
        return tc;
    }

    public void setTc(String tc) {
        this.tc = tc;
    }


    public String getTelNo() {
        return telNo;
    }

    public void setTelNo(String telNo) {
        this.telNo = telNo;
    }


    public void setPassword(String password) {
        this.password = password;
    }


    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = UserRole.valueOf(role).name();
    }


    public boolean isActive() { return active; }

    public void setActive(boolean active) { this.active = active; }

    public int getTokenVersion() { return tokenVersion; }

    public void setTokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; }

    public boolean isEmailVerified() { return emailVerified; }

    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }

    public String getPendingEmail() { return pendingEmail; }

    public void setPendingEmail(String pendingEmail) { this.pendingEmail = EmailAddress.normalize(pendingEmail); }

    @Override
    public boolean isEnabled() { return active; }

    // Spring Security'nin kullanıcı adını aldığı metot.
    // Biz kullanıcı adı olarak email kullanıyoruz.
    @Override
    public String getUsername() {
        return email;
    }


    // Spring Security'nin şifreyi aldığı metot.
    @Override
    public String getPassword() {
        return password;
    }


    // Kullanıcının yetkilerini belirler.
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {

        return List.of(
                new SimpleGrantedAuthority("ROLE_" + role)
        );
    }


    @Override
    public String toString() {
        return "User{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", surname='" + surname + '\'' +
                ", email='" + email + '\'' +
                ", age=" + age +
                ", tc='" + tc + '\'' +
                ", telNo='" + telNo + '\'' +
                '}';
    }
}