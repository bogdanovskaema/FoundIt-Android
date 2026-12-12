package com.example.foundit;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import android.util.Patterns;

import androidx.appcompat.app.AppCompatActivity;

public class RegisterActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        EditText usernameInput =
                findViewById(R.id.usernameInput);

        EditText emailInput =
                findViewById(R.id.emailInput);

        EditText passwordInput =
                findViewById(R.id.passwordInput);

        Button registerButton =
                findViewById(R.id.registerButton);

        registerButton.setOnClickListener(v -> {

            String username =
                    usernameInput.getText().toString().trim();

            String email =
                    emailInput.getText().toString().trim();

            String password =
                    passwordInput.getText().toString();

            if (username.isEmpty() ||
                    email.isEmpty() ||
                    password.isEmpty()) {

                Toast.makeText(this,
                        "Please fill all fields!",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            if (!OnlineAccount.validName(username)) {

                usernameInput.setError(
                        "Use 1–80 characters without @ or /");

                return;
            }

            if (!Patterns.EMAIL_ADDRESS
                    .matcher(email).matches()) {

                emailInput.setError("Invalid email!");

                return;
            }

            if (password.length() < 8 ||
                    !password.matches(".*[a-zA-Z].*") ||
                    !password.matches(".*[0-9].*")) {

                passwordInput.setError(
                        "Minimum 8 characters, one letter and one number");

                return;
            }

            OnlineAccount.register(this, username, email, password, registerButton);
        });
    }
}