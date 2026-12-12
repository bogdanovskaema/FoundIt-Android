package com.example.foundit;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class LoginActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        EditText emailInput = findViewById(R.id.emailInput);

        EditText passwordInput =
                findViewById(R.id.passwordInput);

        Button loginButton =
                findViewById(R.id.loginButton);

        loginButton.setOnClickListener(v -> {

            String identifier =
                    emailInput.getText().toString().trim();

            String password =
                    passwordInput.getText().toString();

            if (identifier.isEmpty() || password.isEmpty()) {

                Toast.makeText(this,
                        "Please fill all fields!",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            OnlineAccount.login(this, identifier, password, loginButton);
        });
    }
}