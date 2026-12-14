package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registry and management service for Customers.
 */
public class CustomerService {

    private final Map<String, Customer> customersById = new LinkedHashMap<>();

    public Customer registerCustomer(String name, String phone, String upiId, Location location) {
        return registerCustomer(name, phone, upiId, location, Money.ZERO);
    }

    public Customer registerCustomer(String name, String phone, String upiId,
                                     Location location, Money initialWallet) {
        Customer customer = new Customer(name, phone, upiId, location, initialWallet);
        customersById.put(customer.getId(), customer);
        return customer;
    }

    public void addCustomer(Customer customer) {
        Objects.requireNonNull(customer, "Customer cannot be null");
        customersById.put(customer.getId(), customer);
    }

    public Customer findById(String customerId) {
        return customersById.get(customerId);
    }

    public List<Customer> getAllCustomers() {
        return Collections.unmodifiableList(new ArrayList<>(customersById.values()));
    }
}
