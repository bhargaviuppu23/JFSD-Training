package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;

import java.time.LocalDateTime;

/**
 * Deterministic seed data for Chennai Metro customers and captains.
 */
public final class ChennaiWorld {

    public final Customer arun;
    public final Customer priya;
    public final Customer karthik;
    public final Customer divya;

    public final Captain muruganBike;
    public final Captain senthilBikeKycPending;
    public final Captain veluAuto;
    public final Captain pandiAutoHighDuesFlagged;
    public final Captain balaAutoBlockedDues;
    public final Captain raviCabEco;
    public final Captain maniCabEcoShortOnly;
    public final Captain sureshCabEco;
    public final Captain kumarCabPrem;
    public final Captain vikramCabPrem;

    private ChennaiWorld(Customer arun, Customer priya, Customer karthik, Customer divya,
                         Captain muruganBike, Captain senthilBikeKycPending,
                         Captain veluAuto, Captain pandiAutoHighDuesFlagged, Captain balaAutoBlockedDues,
                         Captain raviCabEco, Captain maniCabEcoShortOnly, Captain sureshCabEco,
                         Captain kumarCabPrem, Captain vikramCabPrem) {
        this.arun = arun;
        this.priya = priya;
        this.karthik = karthik;
        this.divya = divya;
        this.muruganBike = muruganBike;
        this.senthilBikeKycPending = senthilBikeKycPending;
        this.veluAuto = veluAuto;
        this.pandiAutoHighDuesFlagged = pandiAutoHighDuesFlagged;
        this.balaAutoBlockedDues = balaAutoBlockedDues;
        this.raviCabEco = raviCabEco;
        this.maniCabEcoShortOnly = maniCabEcoShortOnly;
        this.sureshCabEco = sureshCabEco;
        this.kumarCabPrem = kumarCabPrem;
        this.vikramCabPrem = vikramCabPrem;
    }

    public static ChennaiWorld seed(CustomerService customerService,
                                    CaptainService captainService,
                                    LocalDateTime startTime) {
        // 4 Customers spread across Chennai
        Customer arun = customerService.registerCustomer(
                "Arun Kumar", "+91 98401 11111", "arun@okhdfcbank", ChennaiPlaces.EGMORE, Money.of(1500));
        Customer priya = customerService.registerCustomer(
                "Priya Nair", "+91 98402 22222", "priya@okicici", ChennaiPlaces.T_NAGAR, Money.of(2000));
        Customer karthik = customerService.registerCustomer(
                "Karthik Raja", "+91 98403 33333", "karthik@oksbi", ChennaiPlaces.ANNA_NAGAR, Money.of(800));
        Customer divya = customerService.registerCustomer(
                "Divya Sundar", "+91 98404 44444", "divya@okhdfcbank", ChennaiPlaces.VELACHERY, Money.of(600));

        // 10 Captains (at least 2 per vehicle type)
        // Bike captains
        Captain muruganBike = captainService.registerCaptain(
                "Murugan", "+91 98410 10001", ChennaiPlaces.ANNA_NAGAR,
                new Bike("TN-09-AB-1111", "Hero Splendor", "Black"));
        Captain senthilBikeKycPending = captainService.registerCaptain(
                "Senthil", "+91 98410 10002", ChennaiPlaces.VELACHERY,
                new Bike("TN-01-CD-2222", "Bajaj Pulsar", "Blue")); // stays KYC_PENDING

        // Auto captains
        Captain veluAuto = captainService.registerCaptain(
                "Velu", "+91 98410 20001", ChennaiPlaces.ANNA_NAGAR,
                new Auto("TN-09-EF-3333", "Bajaj RE", "Yellow"));
        Captain pandiAutoHighDuesFlagged = captainService.registerExistingCaptain(
                "Pandi", "+91 98410 20002", ChennaiPlaces.EGMORE,
                new Auto("TN-10-GH-4444", "Piaggio Ape", "Yellow"),
                60.0, 5, 18, Money.of(485)); // avg 3.60 (flagged) and ₹485 opening dues
        Captain balaAutoBlockedDues = captainService.registerExistingCaptain(
                "Bala", "+91 98410 20003", ChennaiPlaces.EGMORE,
                new Auto("TN-07-JK-5555", "TVS King", "Yellow"),
                60.0, 4, 18, Money.of(540)); // > ₹500 dues (blocked for cash)

        // Cab Economy captains
        Captain raviCabEco = captainService.registerCaptain(
                "Ravi", "+91 98410 30001", ChennaiPlaces.EGMORE,
                new CabEconomy("TN-09-LM-6666", "Swift Dzire", "White"));
        Captain maniCabEcoShortOnly = captainService.registerCaptain(
                "Mani", "+91 98410 30002", ChennaiPlaces.T_NAGAR,
                new CabEconomy("TN-02-NP-7777", "Hyundai Aura", "Silver"), 12.0); // short trips only
        Captain sureshCabEco = captainService.registerCaptain(
                "Suresh", "+91 98410 30003", ChennaiPlaces.GUINDY,
                new CabEconomy("TN-09-QR-8888", "Toyota Etios", "White"));

        // Cab Premium captains
        Captain kumarCabPrem = captainService.registerCaptain(
                "Kumar", "+91 98410 40001", ChennaiPlaces.VELACHERY,
                new CabPremium("TN-09-ST-9999", "Toyota Innova", "Grey"));
        Captain vikramCabPrem = captainService.registerCaptain(
                "Vikram", "+91 98410 40002", ChennaiPlaces.ADYAR,
                new CabPremium("TN-04-UV-1010", "Kia Carens", "White"));

        Captain[] onlineCaptains = {
                muruganBike, veluAuto, pandiAutoHighDuesFlagged, balaAutoBlockedDues,
                raviCabEco, maniCabEcoShortOnly, sureshCabEco, kumarCabPrem, vikramCabPrem
        };

        for (Captain captain : onlineCaptains) {
            captainService.verifyKyc(captain);
            try {
                captainService.goOnline(captain, captain.getLocation(), startTime);
            } catch (CaptainNotEligibleException e) {
                throw new IllegalStateException("Unexpected seed failure for " + captain.getId(), e);
            }
        }

        return new ChennaiWorld(
                arun, priya, karthik, divya,
                muruganBike, senthilBikeKycPending,
                veluAuto, pandiAutoHighDuesFlagged, balaAutoBlockedDues,
                raviCabEco, maniCabEcoShortOnly, sureshCabEco,
                kumarCabPrem, vikramCabPrem
        );
    }
}
