package com.example.bep20;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.web3j.crypto.*;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.NoOpProcessor;

import java.io.File;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

@SpringBootApplication
public class Bep20Application {

    private static final int[] BIP44_ETH_ACCOUNT_ZERO = {44 | Bip32ECKeyPair.HARDENED_BIT, 60 | Bip32ECKeyPair.HARDENED_BIT, 0 | Bip32ECKeyPair.HARDENED_BIT, 0, 0};

    /**
     * Génère une mnémonique (12 mots) et retourne la seed correspondante (bytes)
     *
     * contrat usdt bep20 0x55d398326f99059ff775485246999027b3197955
     */

    private static final String CONTRACT = "0x55d398326f99059fF775485246999027B3197955";
    private static final String API_KEY = "RZNTGDTA7R4M2AGRQGZM95ERC7PFPBJSR6"; // remplace
    private static final String BASE = "https://api.bscscan.com/api";

    public static String generateMnemonic() {
        SecureRandom random = new SecureRandom();
        byte[] initialEntropy = new byte[16]; // 128 bits -> 12 words
        random.nextBytes(initialEntropy);
        return MnemonicUtils.generateMnemonic(initialEntropy);
    }

    /**
     * Dérive Credentials (adresse / clé privée) pour un index donné
     */
    public static Credentials deriveCredentialsFromMnemonic(String mnemonic, int addressIndex) {
// Générez la seed à partir de la mnémonique (aucun passphrase)
        byte[] seed = MnemonicUtils.generateSeed(mnemonic, null);

// Générer la master keypair BIP32
        Bip32ECKeyPair masterKeypair = Bip32ECKeyPair.generateKeyPair(seed);

// Construire le path up to account/change/index: m/44'/60'/0'/0/index
        int[] path = new int[] {
                44 | Bip32ECKeyPair.HARDENED_BIT,
                60 | Bip32ECKeyPair.HARDENED_BIT,
                0 | Bip32ECKeyPair.HARDENED_BIT,
                0,
                addressIndex
        };

        Bip32ECKeyPair derivedKeyPair = Bip32ECKeyPair.deriveKeyPair(masterKeypair, path);

        ECKeyPair ecKeyPair = ECKeyPair.create(derivedKeyPair.getPrivateKey());
        return Credentials.create(ecKeyPair);
    }

    /**
     * Génère N comptes (addresses) et (optionnellement) sauvegarde des keystores JSON
     */
    public static List<Credentials> generateAccounts(String mnemonic, int count, String password, File outputDir, boolean saveKeystore) throws Exception {
        List<Credentials> list = new ArrayList<>();
        if (saveKeystore && (outputDir == null || !outputDir.exists())) {
            if (!outputDir.mkdirs()) {
                throw new RuntimeException("Impossible de créer le dossier de sortie: " + outputDir);
            }
        }

        for (int i = 0; i < count; i++) {
            Credentials cred = deriveCredentialsFromMnemonic(mnemonic, i);
            list.add(cred);

            if (saveKeystore) {
// WalletUtils.generateWalletFile génère un keystore JSON avec mot de passe
// Le paramètre 'useFullScrypt' false -> legacy, true -> scrypt stronger; choisissez selon besoin
                String fileName = WalletUtils.generateWalletFile(password, cred.getEcKeyPair(), outputDir, false);
                System.out.println("Keystore créé: " + new File(outputDir, fileName).getAbsolutePath());
            }
        }
        return list;
    }

    public static void main(String[] args) {
        SpringApplication.run(Bep20Application.class, args);
    }

    @Bean
    CommandLineRunner run() {
        return args -> {

            // Exemple d'utilisation
            String mnemonic = "recall wall health enlist hundred glide december true ghost guitar collect feel";
            System.out.println("Mnémonique (gardez-la secrète !) :\n" + mnemonic + "\n");

            int numberOfAccounts = 5;
            String password = "votre-mot-de-passe-pour-keystore"; // changez-le
            File outputDir = new File(System.getProperty("user.home"), "bsc-keystores");

            List<Credentials> accounts = generateAccounts(mnemonic, numberOfAccounts, password, outputDir, false);

            for (int i = 0; i < accounts.size(); i++) {
                Credentials cred = accounts.get(i);
                System.out.println("--- Compte #" + i + " ---");
                System.out.println("Adresse: " + cred.getAddress());
                System.out.println("Private Key (hex) : 0x" + cred.getEcKeyPair().getPrivateKey().toString(16));
                System.out.println("PublicKey (hex) : 0x" + cred.getEcKeyPair().getPublicKey().toString(16));
                System.out.println();
            }

            System.out.println("Terminé. Les keystores (si demandés) sont dans : " + outputDir.getAbsolutePath());

        };
    }

    public static void transfert(String amount, String address) throws Exception {

         String BSC_RPC = "https://bsc-dataseed.binance.org/"; // ou ton endpoint Infura/QuickNode
         String PRIVATE_KEY = "0xVOTRE_CLE_PRIVEE"; // ⚠️ Jamais commit !!
         String USDT_CONTRACT = "0x55d398326f99059fF775485246999027B3197955"; // USDT sur BSC

        // Connexion au RPC BSC
        Web3j web3 = Web3j.build(new HttpService(BSC_RPC));

        // Charger les credentials depuis la clé privée
        Credentials credentials = Credentials.create(PRIVATE_KEY);
        System.out.println("Adresse émetteur: " + credentials.getAddress());

        // Définir la politique de gas
        BigInteger gasPrice = web3.ethGasPrice().send().getGasPrice();
        BigInteger gasLimit = BigInteger.valueOf(100_000); // safe pour ERC20 transfer

        ContractGasProvider gasProvider = new StaticGasProvider(gasPrice, gasLimit);

        // Charger le wrapper ERC20 généré
        ERC20 usdt = ERC20.load(USDT_CONTRACT, web3, new RawTransactionManager(web3, credentials), gasProvider);

        // Montant à transférer (exemple: 10 USDT)
        BigInteger decimals = usdt.decimals().send();
        BigDecimal amountHuman = new BigDecimal(amount); // 10 USDT
        BigInteger amountRaw = amountHuman.multiply(BigDecimal.TEN.pow(decimals.intValue())).toBigIntegerExact();

        String to = address; // adresse de réception

        // Exécuter le transfert
        var receipt = usdt.transfer(to, amountRaw).send();

        System.out.println("Transaction hash    : " + receipt.getTransactionHash());
    }



}
